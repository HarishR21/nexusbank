package tech.harishr.nexusbank.core.staffing;

import tech.harishr.nexusbank.core.approval.WorkflowTasks;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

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
@RequestMapping("/internal/v1/staff/transfers")
public class TransferDecisions {
	private final JdbcClient db;
	private final StaffAccess staff;

	private final WorkflowTasks workflows;

	TransferDecisions(JdbcClient db, StaffAccess staff, WorkflowTasks workflows) {
		this.workflows = workflows;
		this.db = db;
		this.staff = staff;
	}

	public enum Action { APPROVE, REJECT, CANCEL, OVERRIDE }
	public record Decision(@NotNull Long version, @NotNull Action action, @Size(max=500) String reason) {}
	record Move(UUID employee, UUID assignment, UUID source, UUID destination, UUID maker,
			UUID sender, UUID receiver, String stage, String reason) {}

	@PostMapping("/{id}/decision")
	@Transactional
	Map<String,String> change(@AuthenticationPrincipal Jwt token, @PathVariable UUID id,
			@Valid @RequestBody Decision input) {
		if (input.action()!=Action.OVERRIDE && input.action()!=Action.CANCEL) {
			throw denied();
		}
		if (input.action()==Action.CANCEL) {
			workflows.cancel(id,staff.resolve(token).id(),input.reason());
		}
		var result = decide(token,id,input);
		if (input.action()==Action.OVERRIDE) {
			workflows.open(id);
		}
		return result;
	}

	@Transactional
	public Map<String,String> decide(@AuthenticationPrincipal Jwt token, @PathVariable UUID id,
			@Valid @RequestBody Decision input) {
		var actor = staff.resolve(token);
		var scope = StaffRequests.scope(actor);
		if (input.action()!=Action.APPROVE && (input.reason()==null || input.reason().isBlank())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
		}
		var move = db.sql("""
				SELECT employee_id AS employee,source_assignment_id AS assignment,source_branch_id AS source,
				destination_branch_id AS destination,requested_by AS maker,source_manager_assignment AS sender,
				destination_manager_assignment AS receiver,stage,reason FROM organization.employee_transfers
				WHERE id=? AND version=? AND expires_at>clock_timestamp()
				AND (?::uuid IS NULL OR source_branch_id=? OR destination_branch_id=?) FOR UPDATE
				""").params(id,input.version(),scope,scope,scope).query(Move.class).optional()
				.orElseThrow(StaffRequests::conflict);
		Transfers.lockBranches(db,move.source(),move.destination());
		String next = authorize(actor,move,input.action(),id);
		UUID original = null;
		if (input.action()==Action.OVERRIDE) {
			original = db.sql("""
					SELECT id FROM organization.transfer_decisions WHERE transfer_id=? AND stage='DESTINATION'
					AND action='REJECT'
					""").param(id).query(UUID.class).single();
		}
		db.sql("""
				INSERT INTO organization.transfer_decisions(transfer_id,stage,action,actor_id,reason,original_decision_id)
				VALUES (?,?,?,?,?,?)
				""").params(id,move.stage(),input.action().name(),actor.id(),input.reason(),original).update();
		String failure = null;
		if ("EXECUTED".equals(next)) {
			failure = blocker(move);
			if (failure == null) {
				execute(id,move,actor.id());
				return Map.of("stage","EXECUTED");
			}
			next = "FAILED";
		}
		if (db.sql("""
				UPDATE organization.employee_transfers SET stage=?,version=version+1,failure_reason=?
				WHERE id=? AND expires_at>clock_timestamp()
				""").params(next,failure,id).update()!=1) {
			throw StaffRequests.conflict();
		}
		return Map.of("stage",next);
	}

	private String authorize(StaffAccess.Access actor, Move move, Action action, UUID id) {
		if (action==Action.CANCEL && actor.id().equals(move.maker()) && move.source().equals(actor.branchId())
				&& Set.of("DESTINATION","OPERATIONS","OVERRIDE").contains(move.stage())) {
			return "CANCELLED";
		}
		if (actor.id().equals(move.maker()) || actor.id().equals(move.employee())) {
			throw denied();
		}
		if ("DECLINED".equals(move.stage()) && action==Action.OVERRIDE) {
			Appointments.requireOperations(actor);
			return "OVERRIDE";
		}
		if (action!=Action.APPROVE && action!=Action.REJECT) {
			throw denied();
		}
		if ("DESTINATION".equals(move.stage())) {
			if (!move.destination().equals(actor.branchId()) || !move.receiver().equals(
					Transfers.currentManager(db,move.destination(),actor.id()))) {
				throw denied();
			}
			return action==Action.APPROVE ? "OPERATIONS" : "DECLINED";
		}
		if (!Set.of("OPERATIONS","OVERRIDE").contains(move.stage())) {
			throw StaffRequests.conflict();
		}
		Appointments.requireOperations(actor);
		if (db.sql("SELECT EXISTS (SELECT FROM organization.transfer_decisions WHERE transfer_id=? AND actor_id=?)")
				.params(id,actor.id()).query(Boolean.class).single()) {
			throw denied();
		}
		return action==Action.APPROVE ? "EXECUTED" : "REJECTED";
	}

	private static ResponseStatusException denied() {
		return new ResponseStatusException(HttpStatus.FORBIDDEN);
	}

	// The caller holds the approval lock. Never insert another decision or change the instruction.
	@Transactional
	public String retry(Jwt token, UUID id, long approvedVersion) {
		var actor = staff.resolve(token);
		Appointments.requireOperations(actor);
		var move = db.sql("""
				SELECT employee_id AS employee,source_assignment_id AS assignment,source_branch_id AS source,
				destination_branch_id AS destination,requested_by AS maker,source_manager_assignment AS sender,
				destination_manager_assignment AS receiver,stage,reason FROM organization.employee_transfers t
				WHERE t.id=? AND stage='FAILED' AND version=? AND expires_at>clock_timestamp()
				AND destination_assignment_id IS NULL AND executed_at IS NULL
				AND EXISTS (SELECT FROM organization.transfer_decisions d WHERE d.transfer_id=t.id
					AND d.stage IN ('OPERATIONS','OVERRIDE') AND d.action='APPROVE')
				AND NOT EXISTS (SELECT FROM organization.transfer_decisions d WHERE d.transfer_id=t.id
					AND d.actor_id=? AND d.stage NOT IN ('OPERATIONS','OVERRIDE'))
				AND NOT EXISTS (SELECT FROM integration.employee_transfer_outbox o WHERE o.transfer_id=t.id)
				FOR UPDATE OF t
				""").params(id,approvedVersion+1,actor.id()).query(Move.class).optional()
				.orElseThrow(StaffRequests::conflict);
		if (actor.id().equals(move.maker()) || actor.id().equals(move.employee())) {
			throw denied();
		}
		Transfers.lockBranches(db,move.source(),move.destination());
		if (db.sql("""
				SELECT EXISTS (SELECT FROM organization.employee_transfers t
				WHERE employee_id=? AND id<>? AND requested_at >=
				(SELECT requested_at FROM organization.employee_transfers WHERE id=?))
				""").params(move.employee(),id,id).query(Boolean.class).single()) {
			throw StaffRequests.conflict();
		}
		String failure = blocker(move);
		if (failure==null) {
			execute(id,move,actor.id());
		} else {
			db.sql("UPDATE organization.employee_transfers SET failure_reason=? WHERE id=?")
					.params(failure,id).update();
		}
		return failure;
	}

	private String blocker(Move move) {
		var managers = db.sql("""
				SELECT a.id FROM organization.employee_assignments a JOIN organization.employees e ON e.id=a.employee_id
				JOIN organization.employee_identities i ON i.employee_id=e.id
				WHERE ((a.id=? AND a.branch_id=? AND a.employee_id=?) OR (a.id=? AND a.branch_id=?))
				AND e.role_code='BM' AND a.manager AND a.ended_at IS NULL AND e.employed AND i.activation_status='ACTIVE'
				ORDER BY a.id FOR UPDATE OF a,e,i
				""").params(move.sender(),move.source(),move.maker(),move.receiver(),move.destination()).query(UUID.class).list();
		if (managers.size()!=2) {
			return "MANAGER_CHANGED";
		}
		if (!Transfers.eligible(db,move.employee(),move.source(),move.assignment(),move.destination())) {
			return "ASSIGNMENT_OR_BRANCH_CHANGED";
		}
		// A legacy cash session without an owner cannot be ruled out for a teller.
		return db.sql("""
				SELECT o.kind FROM organization.branch_obligations o JOIN organization.employees e ON e.id=?
				WHERE o.branch_id=? AND o.resolved_at IS NULL AND (o.assignment_id=? OR
				(o.assignment_id IS NULL AND o.kind='CASH_SESSION' AND e.role_code='TELLER'))
				ORDER BY o.kind LIMIT 1
				""").params(move.employee(),move.source(),move.assignment()).query(String.class).optional().orElse(null);
	}

	private void execute(UUID id, Move move, UUID actor) {
		db.sql("UPDATE organization.employees SET version=version+1 WHERE id=?").param(move.employee()).update();
		var at = db.sql("""
				UPDATE organization.employee_assignments SET ended_at=clock_timestamp()
				WHERE id=? AND ended_at IS NULL RETURNING ended_at
				""").param(move.assignment()).query((rs,n) -> rs.getObject(1,OffsetDateTime.class)).single();
		var assignment = db.sql("""
				INSERT INTO organization.employee_assignments(employee_id,branch_id,manager,started_at,assigned_by,reason)
				VALUES (?,?,false,?,?,?) RETURNING id
				""").params(move.employee(),move.destination(),at,actor,move.reason()).query(UUID.class).single();
		if (db.sql("""
				UPDATE organization.employee_transfers SET stage='EXECUTED',failure_reason=NULL,executed_at=?,destination_assignment_id=?,
				version=version+1 WHERE id=? AND expires_at>clock_timestamp()
				""").params(at,assignment,id).update()!=1) {
			throw StaffRequests.conflict();
		}
		// UUIDv7 timestamp followed by random bits. The event never contains personnel details.
		var random = UUID.randomUUID();
		var event = new UUID((at.toInstant().toEpochMilli()<<16) | 0x7000L | (random.getMostSignificantBits() & 0xfffL),
				random.getLeastSignificantBits());
		db.sql("""
				INSERT INTO integration.employee_transfer_outbox(event_id,transfer_id,event_key,envelope)
				VALUES (?,?,?,jsonb_build_object('eventId',?::uuid,'eventType','employee.transferred','schemaVersion',1,
				'occurredAt',?::text,'source','core-banking-service','correlationId',?::uuid,
				'aggregateType','employee','aggregateId',?::uuid,'data',jsonb_build_object(
				'sourceBranchId',?::uuid,'destinationBranchId',?::uuid,'assignmentId',?::uuid)))
				""").params(event,id,move.employee(),event,at.toInstant().toString(),id,move.employee(),
				move.source(),move.destination(),assignment).update();
	}
}
