package tech.harishr.nexusbank.core.staffing;

import java.util.Set;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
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
@RequestMapping("/internal/v1/staff/requests")
class Appointments {
	private final JdbcClient db;
	private final StaffAccess staff;
	private final ApplicationEventPublisher events;

	Appointments(JdbcClient db, StaffAccess staff, ApplicationEventPublisher events) {
		this.db = db;
		this.staff = staff;
		this.events = events;
	}

	record Invitation(UUID employee, UUID approval) {}
	record Decision(@NotNull Boolean approve, @Size(max=500) String comment) {}
	record Pending(UUID maker, UUID branch, String role, String email) {}

	static boolean direct(String role) {
		return Set.of("BM","AUDITOR","RISK_ANALYST").contains(role);
	}

	static void requireOperations(StaffAccess.Access actor) {
		if (!actor.permittedActions().contains("MANAGE_STAFF")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
	}

	@PostMapping("/{id}/decision")
	void decide(@AuthenticationPrincipal Jwt token, @PathVariable UUID id, @Valid @RequestBody Decision decision) {
		var actor = staff.resolve(token);
		requireOperations(actor);
		process(id, actor.id(), decision);
	}

	void process(UUID id, UUID actor, Decision decision) {
		var request = db.sql("""
				SELECT submitted_by AS maker,branch_id AS branch,role_code AS role,email
				FROM organization.staff_requests WHERE id=? AND status='PENDING' FOR UPDATE
				""").param(id).query(Pending.class).optional().orElseThrow(StaffRequests::conflict);
		if (actor.equals(request.maker()) && !direct(request.role())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		if (!decision.approve() && (decision.comment() == null || decision.comment().isBlank())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
		}
		if (decision.approve() && request.branch() != null) {
			StaffRequests.checkBranch(db, request.branch(), request.maker());
		}
		db.sql("""
				UPDATE organization.staff_requests SET status=?,decided_by=?,decided_at=clock_timestamp(),comment=?
				WHERE id=?
				""").params(decision.approve() ? "APPROVED" : "REJECTED", actor, decision.comment(), id).update();
		if (!decision.approve()) {
			return;
		}
		var employee = UUID.randomUUID();
		if (db.sql("""
				INSERT INTO organization.employees(id,email,role_code,approval_id)
				VALUES (?,?,?,?) ON CONFLICT DO NOTHING
				""").params(employee,request.email(),request.role(),id).update() != 1) {
			throw StaffRequests.conflict();
		}
		if (request.branch() != null) {
			db.sql("""
					INSERT INTO organization.employee_assignments(branch_id,employee_id,manager,assigned_by,reason)
					VALUES (?,?,false,?,'Approved staff appointment')
					""").params(request.branch(),employee,actor).update();
		}
		events.publishEvent(new Invitation(employee,id));
	}

	@PostMapping("/{id}/retry")
	void retry(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
		requireOperations(staff.resolve(token));
		var employee = db.sql("""
				SELECT e.id FROM organization.employees e JOIN organization.staff_requests r ON r.id=e.approval_id
				WHERE r.id=? AND r.status='APPROVED' AND e.employed AND NOT EXISTS
				(SELECT FROM organization.employee_identities i WHERE i.employee_id=e.id) FOR UPDATE OF e
				""").param(id).query(UUID.class).optional().orElseThrow(StaffRequests::conflict);
		events.publishEvent(new Invitation(employee,id));
	}
}
