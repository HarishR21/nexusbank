package tech.harishr.nexusbank.core.staffing;

import tech.harishr.nexusbank.core.approval.WorkflowTasks;

import java.util.List;
import java.util.Map;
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
@RequestMapping("/internal/v1/staff")
public class Transfers {
	private final JdbcClient db;
	private final StaffAccess staff;

	private final WorkflowTasks workflows;

	Transfers(JdbcClient db, StaffAccess staff, WorkflowTasks workflows) {
		this.workflows = workflows;
		this.db = db;
		this.staff = staff;
	}

	public record Request(@NotNull UUID assignment, @NotNull UUID destination, @NotBlank @Size(max=500) String reason) {}

	@GetMapping("/destinations")
	List<Map<String,Object>> destinations(@AuthenticationPrincipal Jwt token) {
		var source = StaffRequests.scope(staff.resolve(token));
		return db.sql("""
				SELECT b.id,b.branch_code,b.name FROM organization.branches b
				JOIN organization.employee_assignments a ON a.branch_id=b.id AND a.manager AND a.ended_at IS NULL
				JOIN organization.employee_identities i ON i.employee_id=a.employee_id AND i.activation_status='ACTIVE'
				WHERE b.id<>? AND b.branch_type='RETAIL_BRANCH' AND b.status='ACTIVE' ORDER BY b.branch_code
				""").param(source).query().listOfRows();
	}

	@PostMapping("/employees/{employee}/transfers")
	public Map<String,UUID> submit(@AuthenticationPrincipal Jwt token, @PathVariable UUID employee,
			@Valid @RequestBody Request input) {
		var actor = staff.resolve(token);
		var source = StaffRequests.scope(actor);
		if (source == null || source.equals(input.destination()) || actor.id().equals(employee)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		lockBranches(db,source,input.destination());
		var maker = currentManager(db,source,actor.id());
		var receiver = currentManager(db,input.destination(),null);
		if (!eligible(db,employee,source,input.assignment(),input.destination())) {
			throw StaffRequests.conflict();
		}
		// A new submission supersedes the opportunity to challenge a previous rejection.
		db.sql("""
				UPDATE organization.employee_transfers SET stage=CASE WHEN stage='DECLINED' THEN 'REJECTED'
				ELSE 'EXPIRED' END,version=version+1 WHERE employee_id=? AND (stage='DECLINED' OR
				(stage IN ('DESTINATION','OPERATIONS','OVERRIDE') AND expires_at<=clock_timestamp()))
				""").param(employee).update();
		var id = db.sql("""
				INSERT INTO organization.employee_transfers(employee_id,source_assignment_id,source_branch_id,
				destination_branch_id,source_manager_assignment,destination_manager_assignment,requested_by,reason)
				VALUES (?,?,?,?,?,?,?,?) ON CONFLICT DO NOTHING RETURNING id
				""").params(employee,input.assignment(),source,input.destination(),maker,receiver,actor.id(),input.reason())
				.query(UUID.class).optional().orElseThrow(StaffRequests::conflict);
		db.sql("""
				INSERT INTO organization.transfer_decisions(transfer_id,stage,action,actor_id,reason)
				VALUES (?,'SOURCE','SUBMIT',?,?)
				""").params(id,actor.id(),input.reason()).update();
		workflows.open(id);
		return Map.of("id",id);
	}

	static void lockBranches(JdbcClient db, UUID source, UUID destination) {
		// Use a consistent order for moves in opposite directions.
		if (db.sql("""
				SELECT id FROM organization.branches WHERE id IN (?,?) AND branch_type='RETAIL_BRANCH'
				ORDER BY id FOR UPDATE
				""").params(source,destination).query(UUID.class).list().size() != 2) {
			throw StaffRequests.conflict();
		}
	}

	static UUID currentManager(JdbcClient db, UUID branch, UUID actor) {
		return db.sql("""
				SELECT a.id FROM organization.employee_assignments a JOIN organization.employees e ON e.id=a.employee_id
				JOIN organization.employee_identities i ON i.employee_id=e.id
				WHERE a.branch_id=? AND a.manager AND a.ended_at IS NULL AND e.employed AND e.role_code='BM'
				AND i.activation_status='ACTIVE' AND (?::uuid IS NULL OR e.id=?) FOR UPDATE OF a,e,i
				""").params(branch,actor,actor).query(UUID.class).optional().orElseThrow(StaffRequests::conflict);
	}

	static boolean eligible(JdbcClient db, UUID employee, UUID source, UUID assignment, UUID destination) {
		return db.sql("""
				SELECT e.id FROM organization.employees e
				JOIN organization.employee_assignments a ON a.employee_id=e.id
				JOIN organization.employee_identities i ON i.employee_id=e.id
				JOIN organization.branches b ON b.id=?
				WHERE a.id=? AND a.branch_id=? AND e.id=? AND e.branch_id=a.branch_id AND e.employed
				AND e.role_code IN ('BO','TELLER') AND i.activation_status='ACTIVE' AND a.ended_at IS NULL
				AND NOT a.manager AND b.status='ACTIVE' FOR UPDATE OF e,a,i
				""").params(destination,assignment,source,employee).query(UUID.class).optional().isPresent();
	}

	@GetMapping("/transfers")
	List<Map<String,Object>> list(@AuthenticationPrincipal Jwt token) {
		var actor = staff.resolve(token);
		var branch = StaffRequests.scope(actor);
		return db.sql("""
				SELECT t.id,t.version,t.reason,t.expires_at,t.failure_reason,e.employee_number,e.role_code,
				s.branch_code AS source,d.branch_code AS destination,t.source_branch_id,t.destination_branch_id,
				CASE WHEN t.expires_at<=clock_timestamp() AND t.stage IN ('DESTINATION','OPERATIONS','OVERRIDE')
				THEN 'EXPIRED' ELSE t.stage END AS stage,t.expires_at>clock_timestamp() AS live,
				t.requested_by=? AS maker,EXISTS (SELECT FROM organization.transfer_decisions x
				WHERE x.transfer_id=t.id AND x.actor_id=? AND x.action='OVERRIDE') AS proposed
				FROM organization.employee_transfers t JOIN organization.employees e ON e.id=t.employee_id
				JOIN organization.branches s ON s.id=t.source_branch_id JOIN organization.branches d ON d.id=t.destination_branch_id
				WHERE (?::uuid IS NULL OR t.source_branch_id=? OR t.destination_branch_id=?) ORDER BY t.requested_at DESC
				""").params(actor.id(),actor.id(),branch,branch,branch).query().listOfRows();
	}

	@GetMapping("/transfers/{id}")
	List<Map<String,Object>> timeline(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
		var branch = StaffRequests.scope(staff.resolve(token));
		return db.sql("""
				SELECT d.stage,d.action,d.reason,d.decided_at,e.employee_number FROM organization.transfer_decisions d
				JOIN organization.employees e ON e.id=d.actor_id JOIN organization.employee_transfers t ON t.id=d.transfer_id
				WHERE t.id=? AND (?::uuid IS NULL OR t.source_branch_id=? OR t.destination_branch_id=?)
				ORDER BY d.decided_at
				""").params(id,branch,branch,branch).query().listOfRows();
	}
}
