package tech.harishr.nexusbank.core.staffing;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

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
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import tech.harishr.nexusbank.core.identity.StaffAccess;

@RestController
@Profile("employee")
@Transactional
@RequestMapping("/internal/v1/staff/employees")
class StaffDirectory {
	private final JdbcClient db;
	private final StaffAccess staff;

	StaffDirectory(JdbcClient db, StaffAccess staff) {
		this.db = db;
		this.staff = staff;
	}

	@GetMapping
	List<Map<String,Object>> list(@AuthenticationPrincipal Jwt token) {
		var branch = StaffRequests.scope(staff.resolve(token));
		return db.sql("""
				SELECT e.id,e.employee_number,e.role_code,e.email,e.version,b.branch_code,r.first_name,r.last_name,
				a.id AS assignment,
				coalesce(e.departure,i.activation_status,'AWAITING_INVITATION') AS status
				FROM organization.employees e LEFT JOIN organization.employee_identities i ON i.employee_id=e.id
				LEFT JOIN organization.staff_requests r ON r.id=e.approval_id
				LEFT JOIN organization.branches b ON b.id=e.branch_id
				LEFT JOIN organization.employee_assignments a ON a.employee_id=e.id AND a.ended_at IS NULL
				WHERE (?::uuid IS NULL OR e.branch_id=?) ORDER BY e.employee_number
				""").params(branch, branch).query().listOfRows();
	}

	record Change(@NotNull Long version, @NotBlank String target, @NotBlank @Size(max=500) String reason) {}
	record Employee(String role, UUID branch, String status) {}

	@PostMapping("/{id}/status")
	void change(@AuthenticationPrincipal Jwt token, @PathVariable UUID id, @Valid @RequestBody Change input) {
		var actor = staff.resolve(token);
		Appointments.requireOperations(actor);
		transition(actor.id(), id, input);
	}

	void transition(UUID actor, UUID id, Change input) {
		if (actor.equals(id)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		// One staffing decision at a time. Count active managers only after acquiring the lock.
		db.sql("SELECT pg_advisory_xact_lock(770080)").query().singleRow();
		var employee = db.sql("""
				SELECT e.role_code AS role,e.branch_id AS branch,i.activation_status AS status
				FROM organization.employees e JOIN organization.employee_identities i ON i.employee_id=e.id
				WHERE e.id=? AND e.employed AND e.version=? FOR UPDATE OF e,i
				""").params(id,input.version()).query(Employee.class).optional().orElseThrow(StaffRequests::conflict);
		boolean leaving = Set.of("RESIGNED","TERMINATED").contains(input.target());
		boolean restoring = "ACTIVE".equals(input.target()) && "SUSPENDED".equals(employee.status());
		boolean suspending = "SUSPENDED".equals(input.target()) && "ACTIVE".equals(employee.status());
		if (!restoring && !suspending && !leaving) {
			throw StaffRequests.conflict();
		}
		if (!restoring && "OM".equals(employee.role()) && "ACTIVE".equals(employee.status())) {
			var active = db.sql("""
					SELECT count(*) FROM organization.employees e JOIN organization.employee_identities i ON i.employee_id=e.id
					WHERE e.employed AND e.role_code='OM' AND i.activation_status='ACTIVE' AND e.id<>?
					""").param(id).query(Long.class).single();
			if (active < 2) {
				throw StaffRequests.conflict();
			}
		}
		if ("BM".equals(employee.role()) && employee.branch() != null && !restoring) {
			var status = db.sql("SELECT status FROM organization.branches WHERE id=? FOR UPDATE")
					.param(employee.branch()).query(String.class).single();
			if (Set.of("ACTIVE","CLOSING").contains(status)) {
				throw StaffRequests.conflict();
			}
			db.sql("UPDATE organization.branches SET version=version+1 WHERE id=?").param(employee.branch()).update();
		}
		if (leaving) {
			db.sql("""
					UPDATE organization.employee_assignments SET ended_at=clock_timestamp()
					WHERE employee_id=? AND ended_at IS NULL
					""").param(id).update();
			db.sql("""
					UPDATE organization.employee_invitations SET status='SUPERSEDED',updated_at=now(),version=version+1
					WHERE identity_id IN (SELECT id FROM organization.employee_identities WHERE employee_id=?)
					AND status='PENDING'
					""").param(id).update();
		}
		db.sql("UPDATE organization.employees SET employed=?,departure=?,version=version+1 WHERE id=?")
				.params(!leaving,leaving ? input.target() : null,id).update();
		db.sql("""
				UPDATE organization.employee_identities SET activation_status=?,valid_after=clock_timestamp(),
				revoked_at=CASE WHEN ? THEN now() ELSE NULL END,session_id=NULL,version=version+1,updated_at=now()
				WHERE employee_id=?
				""").params(leaving ? "REVOKED" : input.target(),leaving,id).update();
		db.sql("""
				INSERT INTO organization.employee_status_history(employee_id,previous_status,new_status,changed_by,reason)
				VALUES (?,?,?,?,?)
				""").params(id,employee.status(),input.target(),actor,input.reason()).update();
	}
}
