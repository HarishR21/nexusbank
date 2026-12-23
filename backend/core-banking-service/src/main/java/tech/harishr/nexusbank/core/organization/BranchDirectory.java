package tech.harishr.nexusbank.core.organization;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import redis.clients.jedis.Jedis;
import redis.clients.jedis.exceptions.JedisException;
import tech.harishr.nexusbank.core.identity.StaffAccess;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@RestController
@Profile("employee")
@RequestMapping("/internal/v1/branches")
@Transactional
class BranchDirectory {
	private final JdbcClient db;
	private final StaffAccess staff;
	private final Branches branches;
	private final JsonMapper json;
	private final String host;
	private final int port;
	private final String environment;

	BranchDirectory(JdbcClient db, StaffAccess staff, Branches branches, JsonMapper json,
			@Value("${REDIS_HOST:127.0.0.1}") String host, @Value("${REDIS_PORT:6379}") int port,
			@Value("${BRANCH_CACHE_ENV:local}") String environment) {
		this.db = db;
		this.staff = staff;
		this.branches = branches;
		this.json = json;
		this.host = host;
		this.port = port;
		this.environment = environment;
	}

	static UUID scope(StaffAccess.Access actor) {
		if (actor.permittedActions().contains("MANAGE_BRANCHES")) {
			return null;
		}
		if ("BM".equals(actor.role()) && actor.branchId() != null) {
			return actor.branchId();
		}
		throw new ResponseStatusException(HttpStatus.FORBIDDEN);
	}

	private static final String DIRECTORY = """
			SELECT b.*,a.id AS appointment,a.employee_id AS manager,e.employee_number
			FROM organization.branches b LEFT JOIN organization.employee_assignments a
			ON a.branch_id=b.id AND a.ended_at IS NULL AND a.manager
			LEFT JOIN organization.employees e ON e.id=a.employee_id
			WHERE b.branch_type='RETAIL_BRANCH'
			""";

	@GetMapping
	JsonNode list(@AuthenticationPrincipal Jwt token, @RequestParam(defaultValue="") String status,
			@RequestParam(defaultValue="") String city, @RequestParam(defaultValue="0") int page) {
		var unit = scope(staff.resolve(token));
		if (page < 0 || page > 500 || city.length() > 100 || status.length() > 16) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
		}
		var revision = db.sql("SELECT revision FROM organization.directory_revision").query(UUID.class).single();
		String key = environment + ":branches:" + revision + ":" + unit + ":" + page + ":"
				+ json.writeValueAsString(List.of(status, city));
		try (var redis = new Jedis(host, port, 300)) {
			var cached = redis.get(key);
			if (cached != null) {
				return json.readTree(cached);
			}
		} catch (JedisException | JacksonException ignored) {
			// Directory reads can proceed without Redis.
		}
		var rows = db.sql(DIRECTORY + """
				AND (?::uuid IS NULL OR b.id=?) AND (?='' OR b.status=?)
				AND (?='' OR lower(b.city)=lower(?)) ORDER BY b.branch_code LIMIT 20 OFFSET ?
				""").params(unit, unit, status, status, city, city, page * 20).query().listOfRows();
		JsonNode result = json.valueToTree(rows);
		try (var redis = new Jedis(host, port, 300)) {
			redis.setex(key, 60, result.toString());
		} catch (JedisException ignored) {
			// Cache writes are optional.
		}
		return result;
	}

	@GetMapping("/{id}")
	Map<String, Object> detail(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
		var unit = scope(staff.resolve(token));
		if (unit != null && !unit.equals(id)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		var data = db.sql(DIRECTORY + " AND b.id=?").param(id).query().listOfRows().stream().findFirst()
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		return Map.of("branch", data, "history", db.sql("""
				SELECT previous_status,new_status,changed_at,reason,changed_by FROM organization.branch_status_history
				WHERE branch_id=? ORDER BY changed_at
				""").param(id).query().listOfRows());
	}

	record Transition(@NotNull Long version, @NotBlank String target, @NotBlank @Size(max=500) String reason) {}

	@PostMapping("/{id}/status-transitions")
	void transition(@AuthenticationPrincipal Jwt token, @PathVariable UUID id, @Valid @RequestBody Transition change) {
		var actor = branches.operations(token);
		var branch = branches.lock(id, change.version());
		boolean activating = "ACTIVE".equals(change.target()) && List.of("DRAFT","SUSPENDED").contains(branch.status());
		boolean suspending = "SUSPENDED".equals(change.target()) && "ACTIVE".equals(branch.status());
		if (!activating && !suspending) {
			throw Branches.conflict();
		}
		if (activating) {
			db.sql("""
					SELECT e.id FROM organization.employees e JOIN organization.employee_identities i ON i.employee_id=e.id
					WHERE e.id=? AND e.branch_id=? AND e.employed AND e.role_code='BM'
					AND i.activation_status='ACTIVE' AND i.identity_issuer=? FOR UPDATE OF e,i
					""").params(branch.manager(), id, token.getIssuer().toString()).query(UUID.class).optional()
					.orElseThrow(Branches::conflict);
		}
		db.sql("""
				UPDATE organization.branches SET status=?,version=version+1,
				activated_at=CASE WHEN ? THEN coalesce(activated_at,now()) ELSE activated_at END WHERE id=?
				""").params(change.target(), activating, id).update();
		branches.history(id, branch.status(), change.target(), actor.id(), change.reason());
	}
}
