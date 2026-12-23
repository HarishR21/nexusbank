package tech.harishr.nexusbank.common.security;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.HttpClientErrorException;

/** Each service authenticates its own caller and supplies its own fixed schema. */
public abstract class PortalSessions {
	private final RestClient provider = providerClient();

	// The browser issuer remains the JWT authority even when containers use internal DNS.
	@org.springframework.beans.factory.annotation.Value("${PORTAL_INTERNAL_ISSUER:}")
	private String internalIssuer = "";

	private String userInfo(Jwt token) {
		String endpoint = internalIssuer.isBlank() ? token.getIssuer().toString() : internalIssuer;
		return endpoint + "/protocol/openid-connect/userinfo";
	}

	private static RestClient providerClient() {
		var factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(2000);
		factory.setReadTimeout(3000);
		return RestClient.builder().requestFactory(factory).build();
	}

	// The resource server already checked the JWT signature, audience and configured issuer.
	// A signed token can outlive its Keycloak session after a password reset.
	private void requireActiveProviderSession(Jwt token) {
		try {
			var response = provider.get().uri(userInfo(token))
					.headers(headers -> headers.setBearerAuth(token.getTokenValue()))
					.retrieve().toBodilessEntity();
			if (!response.getStatusCode().is2xxSuccessful()) {
				throw expired();
			}
		} catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.Forbidden denied) {
			throw expired();
		} catch (RestClientException unavailable) {
			throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
		}
	}

	private static final String LIVE = """
			ended_at IS NULL AND last_activity > clock_timestamp() - interval '15 minutes'
			AND started_at > clock_timestamp() - interval '8 hours'
			""";
	private final JdbcClient database;
	private final String table;
	private final int limit;

	protected PortalSessions(JdbcClient database, boolean employee) {
		this.database = database;
		this.table = employee ? "organization.portal_sessions" : "customer.portal_sessions";
		this.limit = employee ? 1 : 3;
	}

	public abstract Object resolve(Jwt token);

	private JdbcClient.StatementSpec owned(String sql, Jwt token) {
		return database.sql(sql.replace("#sessions", table)).params(token.getIssuer().toString(), token.getSubject());
	}

	// Called inside the same transaction as the owner's current permission check.
	protected void admit(Jwt token) {
		requireActiveProviderSession(token);
		String sid = token.getClaimAsString("sid");
		if (sid == null || sid.isBlank()) {
			throw expired();
		}
		database.sql("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))")
				.param(token.getIssuer() + "|" + token.getSubject()).query((rs, n) -> true).single();
		owned("""
				INSERT INTO #sessions (issuer,subject,provider_session,reference) VALUES (?,?,?,?)
				ON CONFLICT (issuer,subject,provider_session) DO NOTHING
				""", token).params(sid, UUID.randomUUID()).update();
		if (owned("UPDATE #sessions SET last_activity=clock_timestamp() WHERE issuer=? AND subject=? "
				+ "AND provider_session=? AND " + LIVE, token).param(sid).update() != 1) {
			throw expired();
		}
		owned("""
				UPDATE #sessions SET ended_at=clock_timestamp(), end_reason='REPLACED'
				WHERE reference IN (SELECT reference FROM #sessions WHERE issuer=? AND subject=? AND
				""" + LIVE + " ORDER BY started_at DESC, reference OFFSET ?)", token).param(limit).update();
	}

	public record Device(UUID reference, boolean current, Instant lastActivity, Instant expiresAt) {}
	public record Login(Instant timestamp, String outcome, String endReason, UUID reference) {}
	public record History(List<Login> items, UUID nextCursor, List<Instant> denials) {}
	private record ProviderHistory(List<Instant> denials) {}

	private List<Instant> denials(Jwt token) {
		try {
			var result = provider.get().uri(userInfo(token))
					.headers(headers -> headers.setBearerAuth(token.getTokenValue()))
					.header("X-Nexus-History", "denials").retrieve().body(ProviderHistory.class);
			return result == null || result.denials() == null ? List.of() : result.denials();
		} catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.Forbidden denied) {
			throw expired();
		} catch (RestClientException unavailable) {
			throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
		}
	}

	// Background checks must not extend the idle deadline or create a session.
	@GetMapping("/internal/v1/identity/sessions/status")
	public Device status(@AuthenticationPrincipal Jwt token) {
		requireActiveProviderSession(token);
		return owned("""
				SELECT reference,last_activity,
				least(started_at + interval '8 hours',last_activity + interval '15 minutes') AS deadline
				FROM #sessions WHERE issuer=? AND subject=? AND provider_session=? AND
				""" + LIVE, token).param(token.getClaimAsString("sid"))
				.query((rs, n) -> new Device(rs.getObject("reference", UUID.class), true,
						rs.getTimestamp("last_activity").toInstant(), rs.getTimestamp("deadline").toInstant()))
				.optional().orElseThrow(PortalSessions::expired);
	}

	@GetMapping("/internal/v1/identity/sessions")
	@Transactional
	public List<Device> sessions(@AuthenticationPrincipal Jwt token) {
		resolve(token);
		return owned("""
				SELECT reference,provider_session,last_activity,
				least(started_at + interval '8 hours',last_activity + interval '15 minutes') AS deadline
				FROM #sessions WHERE issuer=? AND subject=? AND
				""" + LIVE + " ORDER BY last_activity DESC", token)
				.query((rs, n) -> new Device(rs.getObject("reference", UUID.class),
						rs.getString("provider_session").equals(token.getClaimAsString("sid")),
						rs.getTimestamp("last_activity").toInstant(), rs.getTimestamp("deadline").toInstant())).list();
	}

	@GetMapping("/internal/v1/identity/login-history")
	@Transactional
	public History history(@AuthenticationPrincipal Jwt token, @RequestParam(required = false) UUID cursor) {
		resolve(token);
		var rows = owned("""
				SELECT reference, started_at, end_reason FROM #sessions WHERE issuer=? AND subject=?
				AND started_at >= clock_timestamp() - interval '30 days'
				AND (?::uuid IS NULL OR (started_at,reference) < (SELECT started_at,reference FROM #sessions
				WHERE reference=? AND issuer=? AND subject=?))
				ORDER BY started_at DESC,reference DESC LIMIT 21
				""", token).params(cursor, cursor, token.getIssuer().toString(), token.getSubject())
				.query((rs, n) -> new Login(rs.getTimestamp("started_at").toInstant(), "SUCCESS",
						rs.getString("end_reason"), rs.getObject("reference", UUID.class))).list();
		List<Instant> failures = cursor == null ? denials(token) : List.of();
		return rows.size() > 20 ? new History(rows.subList(0, 20), rows.get(19).reference(), failures)
				: new History(rows, null, failures);
	}

	@DeleteMapping("/internal/v1/identity/sessions/{reference}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Transactional
	public void revoke(@AuthenticationPrincipal Jwt token, @PathVariable UUID reference) {
		resolve(token);
		if (owned("UPDATE #sessions SET ended_at=clock_timestamp(), end_reason='REVOKED' "
				+ "WHERE issuer=? AND subject=? AND reference=? AND " + LIVE, token).param(reference).update() != 1) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
	}

	@DeleteMapping("/internal/v1/identity/sessions/current")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Transactional
	public void logout(@AuthenticationPrincipal Jwt token) {
		owned("UPDATE #sessions SET ended_at=clock_timestamp(), end_reason='LOGOUT' "
				+ "WHERE issuer=? AND subject=? AND provider_session=? AND ended_at IS NULL", token)
				.param(token.getClaimAsString("sid")).update();
	}

	private static ResponseStatusException expired() {
		return new ResponseStatusException(HttpStatus.UNAUTHORIZED);
	}
}
