package tech.harishr.nexusbank.core.identity;

import java.time.Instant;
import java.util.UUID;
import java.util.List;
import tech.harishr.nexusbank.common.security.PortalSessions;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Profile("employee")
public class StaffAccess extends PortalSessions {
	private final JdbcClient db;
	private final StaffInvitations invitations;

	StaffAccess(JdbcClient db, StaffInvitations invitations) {
		super(db, true);
		this.db = db;
		this.invitations = invitations;
	}

	public record Access(UUID id, String employeeNumber, String role, UUID branchId) {
		@com.fasterxml.jackson.annotation.JsonProperty("permittedActions")
		public List<String> permittedActions() {
			return switch (role) {
				case "OM" -> {
					if (branchId != null) {
						throw denied();
					}
					yield List.of("VIEW_STAFF_DASHBOARD", "APPROVE_STAFF_RECOVERY", "MANAGE_OWN_SESSIONS",
							"MANAGE_BRANCHES", "MANAGE_STAFF", "APPROVE_BRANCH_REQUESTS");
				}
				case "BM" -> List.of("VIEW_STAFF_DASHBOARD", "REQUEST_BRANCH_CLOSURE", "REQUEST_STAFF", "APPROVE_STAFF_RECOVERY", "MANAGE_OWN_SESSIONS");
				case "BO", "TELLER", "AUDITOR", "RISK_ANALYST" -> List.of("VIEW_STAFF_DASHBOARD", "MANAGE_OWN_SESSIONS");
				default -> throw denied();
			};
		}
		boolean canRecover(Access target) {
			if (id.equals(target.id)) {
				return false;
			}
			return switch (target.role) {
				case "BO", "TELLER" -> "BM".equals(role) && branchId != null && branchId.equals(target.branchId);
				case "BM", "RISK_ANALYST", "AUDITOR", "OM" -> "OM".equals(role);
				default -> false;
			};
		}
	}

	static boolean usable(String status, Instant expires, Instant now) {
		return "PENDING".equals(status) && now.isBefore(expires);
	}

	@GetMapping("/internal/v1/identity")
	@Transactional
	public Access resolve(@AuthenticationPrincipal Jwt token) {
		String sid = token.getClaimAsString("sid");
		if (!"employee-portal".equals(token.getClaimAsString("azp")) || sid == null || sid.isBlank()
				|| !"totp".equals(token.getClaimAsString("staff_mfa"))
				|| !Boolean.TRUE.equals(token.getClaim("email_verified"))) {
			throw denied();
		}
		String proofTime = token.getClaimAsString("staff_started");
		if (proofTime == null || !proofTime.matches("[0-9]{13}")) {
			throw denied();
		}
		long started = Long.parseLong(proofTime);
		var row = db.sql("""
				SELECT i.*, e.employee_number, e.role_code, e.branch_id
				FROM organization.employee_identities i JOIN organization.employees e ON e.id=i.employee_id
				WHERE identity_issuer=? AND identity_subject=? AND e.employed
				AND activation_status IN ('ACTIVE','INVITATION_PENDING')
				AND valid_after < to_timestamp(? / 1000.0) FOR UPDATE
				""").params(token.getIssuer().toString(), token.getSubject(), started)
				.query().listOfRows().stream().findFirst().orElseThrow(StaffAccess::denied);
		var identity = (UUID) row.get("id");
		if ("INVITATION_PENDING".equals(row.get("activation_status"))) {
			var invitation = db.sql("""
					SELECT id,status,expires_at,clock_timestamp() AS current_time_utc
					FROM organization.employee_invitations WHERE identity_id=? AND provider_reference=?
					AND status='PENDING' FOR UPDATE
					""").params(identity, token.getSubject()).query((rs, n) -> {
				if (!usable(rs.getString("status"), rs.getTimestamp("expires_at").toInstant(),
						rs.getTimestamp("current_time_utc").toInstant())) {
					throw denied();
				}
				return rs.getObject("id", UUID.class);
			}).optional().orElseThrow(StaffAccess::denied);
			db.sql("""
					UPDATE organization.employee_invitations SET status='CONSUMED', consumed_at=now(),
					updated_at=now(), version=version+1 WHERE id=?
					""").param(invitation).update();
		}
		if (!sid.equals(row.get("session_id"))) {
			if (row.get("session_started") instanceof Long previous && previous >= started) {
				throw denied();
			}
			db.sql("""
					UPDATE organization.employee_identities SET activation_status='ACTIVE',
					activated_at=coalesce(activated_at,now()),session_id=?, session_started=?,updated_at=now(),
					version=version+1 WHERE id=?
					""").params(sid, started, identity).update();
		}
		admit(token);
		var actor = new Access((UUID) row.get("employee_id"), (String) row.get("employee_number"),
				(String) row.get("role_code"), (UUID) row.get("branch_id"));
		actor.permittedActions();
		return actor;
	}

	@PostMapping("/internal/v1/staff-recoveries/{id}/approve")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Transactional
	public void approve(@PathVariable UUID id, @AuthenticationPrincipal Jwt token) {
		var manager = resolve(token);
		var row = db.sql("""
				SELECT e.id, e.employee_number, e.role_code, e.branch_id, i.id AS identity_id, i.identity_subject
				FROM organization.employee_recoveries r JOIN organization.employees e ON r.employee_id=e.id
				JOIN organization.employee_identities i ON i.employee_id=e.id
				WHERE r.id=? AND r.approved_by IS NULL AND e.employed AND i.activation_status='ACTIVE'
				AND i.identity_issuer=? FOR UPDATE
				""").params(id, token.getIssuer().toString()).query().listOfRows().stream().findFirst()
				.orElseThrow(StaffAccess::denied);
		var target = new Access((UUID) row.get("id"), (String) row.get("employee_number"),
				(String) row.get("role_code"), (UUID) row.get("branch_id"));
		if (!manager.canRecover(target)) {
			throw denied();
		}
		var identity = (UUID) row.get("identity_id");
		db.sql("UPDATE organization.employee_recoveries SET approved_by=?, approved_at=now() WHERE id=?")
				.params(manager.id(), id).update();
		db.sql("""
				UPDATE organization.employee_identities SET activation_status='INVITATION_PENDING',
				valid_after=clock_timestamp(),session_id=NULL,updated_at=now(),version=version+1 WHERE id=?
				""").param(identity).update();
		invitations.recover(identity, (String) row.get("identity_subject"), id);
		db.sql("""
				UPDATE organization.portal_sessions SET ended_at=clock_timestamp(),end_reason='MFA_RECOVERY'
				WHERE issuer=? AND subject=? AND ended_at IS NULL
				""").params(token.getIssuer().toString(), row.get("identity_subject")).update();
	}

	private static ResponseStatusException denied() {
		return new ResponseStatusException(HttpStatus.FORBIDDEN);
	}
}
