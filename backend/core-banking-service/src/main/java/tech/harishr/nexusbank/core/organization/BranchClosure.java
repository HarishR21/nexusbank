package tech.harishr.nexusbank.core.organization;

import tech.harishr.nexusbank.core.approval.Execution;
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
@RequestMapping("/internal/v1/branches/{id}")
@Transactional
public class BranchClosure {
	private final JdbcClient db;
	private final Branches branches;
	private final StaffAccess staff;

	private final WorkflowTasks workflows;
	private final Execution execution;

	BranchClosure(JdbcClient db, Branches branches, StaffAccess staff, WorkflowTasks workflows, Execution execution) {
		this.execution = execution;
		this.workflows = workflows;
		this.db = db;
		this.branches = branches;
		this.staff = staff;
	}

	List<Map<String,Object>> blockers(UUID id) {
		return db.sql("SELECT kind,remaining FROM organization.closure_blockers WHERE branch_id=? ORDER BY kind")
				.param(id).query().listOfRows();
	}

	@GetMapping("/closure-checklist")
	Map<String,Object> checklist(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
		var scope = BranchDirectory.scope(staff.resolve(token));
		if (scope != null && !scope.equals(id)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		return Map.of("blockers", blockers(id), "requests", db.sql("""
				SELECT id,requested_by,reason,decision,decision_reason,decided_by,requested_at
				FROM organization.branch_closures WHERE branch_id=? ORDER BY requested_at DESC
				""").param(id).query().listOfRows());
	}

	public record Action(@NotNull Long version, @NotBlank @Size(max=500) String reason, UUID requestId) {}

	@PostMapping("/closure-requests")
	void request(@AuthenticationPrincipal Jwt token, @PathVariable UUID id, @Valid @RequestBody Action input) {
		var actor = staff.resolve(token);
		if (!id.equals(actor.branchId()) || !actor.permittedActions().contains("REQUEST_BRANCH_CLOSURE")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		var branch = branches.lock(id, input.version());
		if (!actor.id().equals(branch.manager()) || !List.of("ACTIVE","SUSPENDED").contains(branch.status())) {
			throw Branches.conflict();
		}
		var reference = db.sql("""
				INSERT INTO organization.branch_closures(branch_id,appointment_id,requested_by,reason)
				VALUES (?,?,?,?) ON CONFLICT DO NOTHING RETURNING id
				""").params(id, branch.appointment(), actor.id(), input.reason()).query(UUID.class)
				.optional().orElseThrow(Branches::conflict);
		db.sql("UPDATE organization.branches SET version=version+1 WHERE id=?").param(id).update();
		workflows.open(reference);
	}

	public void decide(@AuthenticationPrincipal Jwt token, @PathVariable UUID id, @PathVariable String decision,
			@Valid @RequestBody Action input) {
		var actor = branches.operations(token);
		var branch = branches.lock(id, input.version());
		boolean approve = "approve".equals(decision);
		if (!List.of("ACTIVE","SUSPENDED").contains(branch.status()) || input.requestId() == null) {
			throw Branches.conflict();
		}
		int updated = db.sql("""
				UPDATE organization.branch_closures SET decision=?,decided_by=?,decided_at=now(),decision_reason=?
				WHERE id=? AND branch_id=? AND decision IS NULL AND requested_by<>?
				AND (NOT ? OR appointment_id=?)
				""").params(approve ? "APPROVED" : "REJECTED", actor.id(), input.reason(), input.requestId(),
				id, actor.id(), approve, branch.appointment()).update();
		if (updated != 1) {
			throw Branches.conflict();
		}
		if (approve) {
			db.sql("UPDATE organization.branches SET status='CLOSING',version=version+1 WHERE id=?").param(id).update();
			branches.history(id, branch.status(), "CLOSING", actor.id(), input.reason());
		} else {
			db.sql("UPDATE organization.branches SET version=version+1 WHERE id=?").param(id).update();
		}
	}

	@PostMapping("/close")
	void close(@AuthenticationPrincipal Jwt token, @PathVariable UUID id, @Valid @RequestBody Action input) {
		var actor = branches.operations(token);
		var branch = branches.lock(id, input.version());
		if (!"CLOSING".equals(branch.status()) || branch.appointment() == null || !blockers(id).isEmpty()) {
			throw Branches.conflict();
		}
		var reference = db.sql("""
				SELECT id FROM organization.branch_closures WHERE branch_id=? AND decision='APPROVED'
				AND appointment_id=? FOR UPDATE
				""").params(id, branch.appointment()).query(UUID.class).optional().orElseThrow(Branches::conflict);
		execution.confirmClosure(reference,actor.id(),input.reason(),
				() -> finish(id,branch.appointment(),actor.id(),input.reason()));
	}

	private void finish(UUID id, UUID appointment, UUID actor, String reason) {
		branches.endAppointment(appointment);
		if (db.sql("""
				UPDATE organization.branches SET status='CLOSED',closed_at=now(),version=version+1
				WHERE id=? AND NOT EXISTS (SELECT FROM organization.employees WHERE branch_id=?)
				AND NOT EXISTS (SELECT FROM organization.employee_assignments WHERE branch_id=? AND ended_at IS NULL)
				""").params(id, id, id).update() != 1) {
			throw Branches.conflict();
		}
		branches.history(id, "CLOSING", "CLOSED", actor, reason);
	}
}
