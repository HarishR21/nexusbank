package tech.harishr.nexusbank.core.approval;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.flowable.engine.ProcessEngine;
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

import tech.harishr.nexusbank.core.identity.StaffAccess;
import tech.harishr.nexusbank.core.identity.StaffAccess.Access;
import tech.harishr.nexusbank.core.organization.BranchClosure;
import tech.harishr.nexusbank.core.staffing.Appointments;
import tech.harishr.nexusbank.core.staffing.TransferDecisions;
import tech.harishr.nexusbank.core.staffing.Transfers;

@RestController
@Profile("employee")
@RequestMapping("/internal/v1/staff/approvals")
@Transactional
class Approvals {
	private final JdbcClient db;
	private final ProcessEngine engine;
	private final WorkflowTasks workflows;
	private final StaffAccess staff;
	private final Appointments appointments;
	private final TransferDecisions transfers;
	private final BranchClosure closures;
	private final Transfers submissions;
	private final Execution execution;

	Approvals(JdbcClient db, ProcessEngine engine, WorkflowTasks workflows, StaffAccess staff,
			Appointments appointments, TransferDecisions transfers, BranchClosure closures, Transfers submissions, Execution execution) {
		this.execution = execution;
		this.submissions = submissions;
		this.db = db;
		this.engine = engine;
		this.workflows = workflows;
		this.staff = staff;
		this.appointments = appointments;
		this.transfers = transfers;
		this.closures = closures;
	}

	enum Queue { PENDING, SUBMITTED, CORRECTIONS, PARTIAL, ESCALATIONS, HISTORY, FAILED }
	enum Action { CLAIM, REASSIGN, APPROVE, REJECT, RETURN, CANCEL, ESCALATE }
	record Command(@NotBlank String task, int revision, @NotNull Action action,
			@Size(max=500) String reason, String recipient) {}

	private static final String SELECT = """
			SELECT w.*,m.employee_number AS submitted_by,o.employee_number AS owner,
				(SELECT count(*) FROM workflow.execution_attempts a WHERE a.request_id=w.id) AS attempt,
				coalesce(w.execution='FAILED' AND w.status='APPROVED' AND w.deadline>clock_timestamp()
					AND EXISTS (SELECT FROM workflow.execution_attempts a WHERE a.request_id=w.id AND a.outcome='FAILED')
					AND w.kind IN ('DESTINATION','OPERATIONS','OVERRIDE') AND :role='OM'
					AND w.maker<>:actor AND w.requester<>:actor AND w.subject<>:actor
					AND NOT EXISTS (SELECT FROM organization.transfer_decisions d WHERE d.transfer_id=w.reference
						AND d.actor_id=:actor AND d.stage NOT IN ('OPERATIONS','OVERRIDE'))
					AND NOT EXISTS (SELECT FROM organization.employee_transfers t
						WHERE t.employee_id=w.subject AND t.id<>w.reference AND t.requested_at >=
						(SELECT requested_at FROM organization.employee_transfers WHERE id=w.reference)),false) AS retryable,
				w.deadline>clock_timestamp() AND w.task IS NOT NULL AS live,
				w.maker=:actor OR w.requester=:actor AS mine,
				w.maker=:actor AND w.kind<>'RECOVERY' AND (w.kind='OVERRIDE' AND :role='OM'
					OR w.kind<>'OVERRIDE' AND w.branch IS NOT DISTINCT FROM CAST(:branch AS uuid))
					AND w.deadline>clock_timestamp() AND (w.task IS NOT NULL OR w.status='RETURNED') AS editable,
				w.role=:role AND w.scope IS NOT DISTINCT FROM CAST(:branch AS uuid)
				AND w.maker<>:actor AND w.requester<>:actor AND w.subject IS DISTINCT FROM :actor
				AND NOT EXISTS (SELECT FROM organization.transfer_decisions d WHERE d.transfer_id=w.reference
					AND d.actor_id=:actor) AS eligible
			FROM workflow.requests w JOIN organization.employees m ON m.id=w.maker
			LEFT JOIN organization.employees o ON o.id=w.owner_id
			""";

	private JdbcClient.StatementSpec scoped(String sql, Access actor) {
		if (!actor.permittedActions().contains("APPROVE_STAFF_RECOVERY")
				|| ("BM".equals(actor.role()) && actor.branchId()==null)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		return db.sql(sql).param("actor",actor.id()).param("role",actor.role()).param("branch",actor.branchId());
	}

	@GetMapping
	List<Map<String,Object>> list(@AuthenticationPrincipal Jwt token,
			@RequestParam(defaultValue="PENDING") Queue status, @RequestParam(defaultValue="0") int page) {
		var actor = staff.resolve(token);
		// Verified recovery records may also arrive outside the staff portal.
		if (status==Queue.PENDING) {
			workflows.open(null);
		}
		String filter = switch (status) {
			case PENDING -> "live AND eligible";
			case SUBMITTED -> "mine";
			case CORRECTIONS -> "editable AND status='RETURNED'";
			case PARTIAL -> "live AND status='PARTIALLY_APPROVED' AND (eligible OR mine)";
			case ESCALATIONS -> "escalated AND :role='OM' AND (live OR status='RETURNED')";
			case FAILED -> "execution='FAILED' AND (mine OR :role='OM')";
			case HISTORY -> "NOT live AND (mine OR :role='OM' OR scope=:branch OR branch=:branch)";
		};
		return scoped("SELECT * FROM ("+SELECT+") q WHERE "+filter+
				(status==Queue.PENDING ? " ORDER BY deadline,id" : " ORDER BY submitted DESC,id")+
				" LIMIT 20 OFFSET :offset",actor).param("offset",20L*Math.max(0,page)).query().listOfRows();
	}

	private Map<String,Object> request(UUID id, Access actor, boolean lock) {
		var row = scoped(SELECT+" WHERE w.id=:id"+(lock ? " FOR UPDATE OF w" : ""),actor)
				.param("id",id).query().listOfRows().stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		boolean visible = Boolean.TRUE.equals(row.get("mine")) || Boolean.TRUE.equals(row.get("eligible"))
				|| "OM".equals(actor.role()) || actor.branchId().equals(row.get("branch"))
				|| actor.branchId().equals(row.get("scope"));
		if (!visible) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		return row;
	}

	@GetMapping("/{id}")
	Map<String,Object> detail(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) throws IOException {
		var actor = staff.resolve(token);
		var row = request(id,actor,false);
		var events = db.sql("""
				SELECT e.node,e.action,e.reason,e.recorded,coalesce(a.employee_number,'System') AS actor,b.employee_number AS recipient
				FROM workflow.events e LEFT JOIN organization.employees a ON a.id=e.actor
				LEFT JOIN organization.employees b ON b.id=e.recipient WHERE request_id=? ORDER BY e.id
				""").param(id).query().listOfRows();
		String xml;
		try (var model = engine.getRepositoryService().getProcessModel((String)row.get("definition"))) {
			xml = new String(model.readAllBytes(),StandardCharsets.UTF_8);
		}
		var attempts = db.sql("""
				SELECT a.attempt,a.recorded,a.outcome,a.failure,a.reason,e.employee_number AS actor
				FROM workflow.execution_attempts a LEFT JOIN organization.employees e ON e.id=a.actor
				WHERE a.request_id=? ORDER BY a.attempt
				""").param(id).query().listOfRows();
		return Map.of("item",row,"events",events,"diagram",xml,"attempts",attempts);
	}

	record Retry(int revision, int attempt, @NotBlank @Size(max=500) String reason) {}

	@PostMapping("/{id}/retry")
	Map<String,String> retry(@AuthenticationPrincipal Jwt token, @PathVariable UUID id, @Valid @RequestBody Retry input) {
		var actor = staff.resolve(token);
		if (!"OM".equals(actor.role())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		var row = request(id,actor,true);
		if (!Boolean.TRUE.equals(row.get("retryable")) || !Objects.equals(row.get("revision"),input.revision())) {
			throw conflict();
		}
		var outcome = execution.retry(id,actor.id(),input.attempt(),input.reason().strip(),
				() -> transfers.retry(token,(UUID)row.get("reference"),(Long)row.get("business_version")));
		return Map.of("execution",outcome);
	}

	@PostMapping("/{id}")
	void act(@AuthenticationPrincipal Jwt token, @PathVariable UUID id, @Valid @RequestBody Command command) {
		var actor = staff.resolve(token);
		var row = request(id,actor,true);
		String reason = command.reason()==null ? "" : command.reason().strip();
		if (command.action()==Action.CANCEL) {
			requireMaker(row,command.task(),command.revision(),reason);
			workflows.withdraw(id,actor.id(),reason);
			return;
		}
		if (!command.task().equals(row.get("task")) || !Objects.equals(command.revision(),row.get("revision"))
				|| !Boolean.TRUE.equals(row.get("live"))) {
			throw conflict();
		}
		if (!Boolean.TRUE.equals(row.get("eligible"))) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		var tasks = engine.getTaskService();
		var task = tasks.createTaskQuery().taskId(command.task()).singleResult();
		UUID owner = (UUID)row.get("owner_id");
		if (task==null || !Objects.equals(task.getAssignee(),Objects.toString(owner,null))) {
			throw conflict();
		}
		if ((command.action()==Action.RETURN || command.action()==Action.ESCALATE
				|| command.action()==Action.REJECT || command.action()==Action.REASSIGN
				|| command.action()==Action.APPROVE && "CLOSURE".equals(row.get("kind"))) && reason.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
		}
		UUID recipient = null;
		switch (command.action()) {
			case CLAIM -> {
				if (owner!=null) {
					throw conflict();
				}
				recipient = actor.id();
				tasks.claim(task.getId(),recipient.toString());
			}
			case REASSIGN -> {
				if (owner==null || !"OM".equals(actor.role())) {
					throw conflict();
				}
				recipient = db.sql("""
						SELECT e.id FROM organization.employees e JOIN organization.employee_identities i
						ON i.employee_id=e.id WHERE e.employee_number=? AND e.employed AND e.role_code='OM'
						AND e.branch_id IS NULL AND i.activation_status='ACTIVE' AND e.id<>?
						""").params(command.recipient(),owner).query(UUID.class).optional().orElseThrow(Approvals::conflict);
				var target = new Access(recipient,command.recipient(),"OM",null);
				if (!Boolean.TRUE.equals(request(id,target,false).get("eligible"))) {
					throw conflict();
				}
				tasks.setAssignee(task.getId(),recipient.toString());
			}
			case RETURN, ESCALATE, APPROVE, REJECT -> {
				if (!actor.id().equals(owner)) {
					throw conflict();
				}
			}
		}
		if (command.action()==Action.RETURN) {
			if ("RECOVERY".equals(row.get("kind"))) {
				throw conflict();
			}
			workflows.stop(id,actor.id(),"RETURN","RETURNED",reason);
			return;
		}
		if (command.action()==Action.ESCALATE) {
			if (Boolean.TRUE.equals(row.get("escalated"))) {
				throw conflict();
			}
			workflows.alert(id,actor.id(),true,reason);
			return;
		}
		workflows.log(id,actor.id(),command.action().name(),recipient,reason);
		if (recipient!=null) {
			db.sql("UPDATE workflow.requests SET owner_id=? WHERE id=?").params(recipient,id).update();
			return;
		}
		decide(token,actor.id(),id,row,command.action()==Action.APPROVE,reason);
	}

	private void requireMaker(Map<String,Object> row, String task, int revision, String reason) {
		if (!Boolean.TRUE.equals(row.get("editable")) || !Objects.equals(row.get("revision"),revision)
				|| !task.equals(row.get("task")==null ? row.get("returned_task") : row.get("task"))) {
			throw conflict();
		}
		if (reason.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
		}
	}

	record Revision(@NotBlank String task, int revision, @NotBlank @Size(max=500) String amendment,
			@Size(max=4) String destination) {}

	@PostMapping("/{id}/revisions")
	void revise(@AuthenticationPrincipal Jwt token, @PathVariable UUID id, @Valid @RequestBody Revision change) {
		var actor = staff.resolve(token);
		var row = request(id,actor,true);
		String amendment = change.amendment().strip();
		requireMaker(row,change.task(),change.revision(),amendment);
		var reference = (UUID)row.get("reference");
		workflows.stop(id,actor.id(),"SUPERSEDE","SUPERSEDED",amendment);
		switch ((String)row.get("kind")) {
			case "APPOINTMENT" -> {
				if (amendment.length()>100 || db.sql("""
						UPDATE organization.staff_requests SET designation=? WHERE id=? AND submitted_by=?
						AND status='PENDING' AND designation<>?
						""").params(amendment,reference,actor.id(),amendment).update()!=1) {
					throw conflict();
				}
			}
			case "CLOSURE" -> {
				if (db.sql("""
						UPDATE organization.branch_closures c SET reason=? WHERE id=? AND requested_by=?
						AND decision IS NULL AND reason<>? AND EXISTS (SELECT FROM organization.employee_assignments a
							WHERE a.id=c.appointment_id AND a.ended_at IS NULL AND a.employee_id=c.requested_by)
						""").params(amendment,reference,actor.id(),amendment).update()!=1) {
					throw conflict();
				}
			}
			case "DESTINATION","OPERATIONS" -> {
				replaceTransfer(token,id,reference,actor,amendment,change.destination());
				return;
			}
			case "OVERRIDE" -> {
				// The original override justification remains part of the evidence.
			}
			default -> throw conflict();
		}
		workflows.restart(id,actor.id(),amendment);
	}

	record Replacement(UUID employee, UUID assignment, UUID destination) {}

	private void replaceTransfer(Jwt token, UUID id, UUID reference, Access actor, String reason, String code) {
		var move = db.sql("""
				UPDATE organization.employee_transfers t SET stage='CANCELLED',version=t.version+1
				FROM organization.branches b WHERE t.id=? AND t.requested_by=? AND t.source_branch_id=?
				AND t.stage IN ('DESTINATION','OPERATIONS') AND t.expires_at>clock_timestamp()
				AND (CASE WHEN nullif(?, '') IS NULL THEN b.id=t.destination_branch_id ELSE b.branch_code=? END)
				AND (t.reason<>? OR b.id<>t.destination_branch_id)
				RETURNING t.employee_id AS employee,t.source_assignment_id AS assignment,b.id AS destination
				""").params(reference,actor.id(),actor.branchId(),code,code,reason)
				.query(Replacement.class).optional().orElseThrow(Approvals::conflict);
		var next = submissions.submit(token,move.employee(),
				new Transfers.Request(move.assignment(),move.destination(),reason)).get("id");
		var review = db.sql("""
				UPDATE workflow.requests fresh SET previous_id=old.id,revision=old.revision+1,
					submitted=old.submitted,deadline=old.deadline
				FROM workflow.requests old WHERE old.id=? AND fresh.reference=? AND old.deadline>clock_timestamp()
				RETURNING fresh.id
				""").params(id,next).query(UUID.class).optional().orElseThrow(Approvals::conflict);
		db.sql("""
				UPDATE organization.employee_transfers SET expires_at=(SELECT deadline FROM workflow.requests WHERE id=?)
				WHERE id=?
				""").params(id,next).update();
		workflows.log(review,actor.id(),"RESUBMIT",null,reason);
	}

	private void decide(Jwt token, UUID actor, UUID id, Map<String,Object> row, boolean approve, String reason) {
		String kind = (String)row.get("kind");
		boolean partial = approve && "DESTINATION".equals(kind) && "reviewTask".equals(row.get("node"));
		String status = !approve ? "REJECTED" : partial ? "PARTIALLY_APPROVED" : "APPROVED";
		workflows.complete(id,(String)row.get("instance"),(String)row.get("task"),status);
		if (!approve || partial) {
			applyDecision(token,row,approve,reason,partial);
		} else if ("CLOSURE".equals(kind)) {
			applyDecision(token,row,true,reason,false);
			execution.begin(id,actor,Execution.Mode.CONFIRMATION,() -> null);
		} else {
			execution.begin(id,actor,Execution.Mode.AUTOMATIC,() -> applyDecision(token,row,true,reason,false));
		}
	}

	private String applyDecision(Jwt token, Map<String,Object> row, boolean approve, String reason, boolean partial) {
		var reference = (UUID)row.get("reference");
		var version = (Long)row.get("business_version");
		switch ((String)row.get("kind")) {
			case "APPOINTMENT" -> appointments.decide(token,reference,new Appointments.Decision(approve,reason));
			case "CLOSURE" -> closures.decide(token,(UUID)row.get("branch"),approve ? "approve" : "reject",
					new BranchClosure.Action(version,reason,reference));
			case "RECOVERY" -> {
				if (approve) {
					staff.approve(reference,token);
				}
			}
			case "DESTINATION","OPERATIONS","OVERRIDE" -> {
				var action = approve ? TransferDecisions.Action.APPROVE : TransferDecisions.Action.REJECT;
				String stage = transfers.decide(token,reference,new TransferDecisions.Decision(version,action,reason)).get("stage");
				if (partial != "OPERATIONS".equals(stage)) {
					throw conflict();
				}
				if ("FAILED".equals(stage)) {
					return db.sql("SELECT failure_reason FROM organization.employee_transfers WHERE id=?")
							.param(reference).query(String.class).single();
				}
				if (approve && !partial && !"EXECUTED".equals(stage)) {
					throw conflict();
				}
			}
			default -> throw conflict();
		}
		return null;
	}

	private static ResponseStatusException conflict() {
		return new ResponseStatusException(HttpStatus.CONFLICT);
	}
}
