package tech.harishr.nexusbank.core.approval;

import java.util.Map;
import java.util.UUID;

import org.flowable.engine.ProcessEngine;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("employee")
@Transactional
public class WorkflowTasks {
	private final JdbcClient db;
	private final ProcessEngine engine;

	WorkflowTasks(JdbcClient db, ProcessEngine engine) {
		this.db = db;
		this.engine = engine;
	}

	@EventListener(ApplicationReadyEvent.class)
	public void importPending() {
		open(null);
		catchUp();
	}

	record Start(UUID id, String kind) {}

	public void open(UUID reference) {
		var created = db.sql("""
				INSERT INTO workflow.requests(reference,revision,kind,maker,requester,branch,subject,evidence,
				submitted,deadline,role,scope,business_version)
				SELECT s.reference,coalesce((SELECT max(w.revision)+1 FROM workflow.requests w
					WHERE w.reference=s.reference),s.revision),s.kind,s.maker,s.requester,s.branch,s.subject,
					s.evidence,s.submitted,s.deadline,s.role,s.scope,s.business_version
				FROM workflow.sources s WHERE (?::uuid IS NULL OR s.reference=?) AND NOT EXISTS
				(SELECT FROM workflow.requests w WHERE w.reference=s.reference
					AND (s.kind<>'OVERRIDE' OR w.kind='OVERRIDE'))
				ORDER BY s.reference ON CONFLICT DO NOTHING RETURNING id,kind
				""").params(reference,reference).query(Start.class).list();
		for (var start : created) {
			launch(start);
		}
	}

	private void launch(Start start) {
		String key = "DESTINATION".equals(start.kind()) ? "transfer" : "review";
		var process = engine.getRuntimeService().startProcessInstanceByKey(key,start.id().toString());
		var task = engine.getTaskService().createTaskQuery().processInstanceId(process.getId()).singleResult();
		db.sql("UPDATE workflow.requests SET definition=?,instance=?,task=?,node=? WHERE id=?")
					.params(process.getProcessDefinitionId(),process.getId(),task.getId(),task.getTaskDefinitionKey(),
							start.id()).update();
	}

	// Rebuild the snapshot from the business record. Never carry a checker or a task to a new revision.
	void restart(UUID previous, UUID actor, String amendment) {
		var next = db.sql("""
				INSERT INTO workflow.requests(reference,revision,kind,maker,requester,branch,subject,evidence,
						submitted,deadline,role,scope,business_version,previous_id)
				SELECT s.reference,w.revision+1,s.kind,s.maker,s.requester,s.branch,s.subject,
					CASE WHEN s.kind='OVERRIDE' THEN s.evidence || ' / Amended justification: ' || ? ELSE s.evidence END,
					w.submitted,w.deadline,s.role,s.scope,s.business_version,w.id
				FROM workflow.requests w JOIN workflow.sources s ON s.reference=w.reference
				WHERE w.id=? AND w.deadline>clock_timestamp() AND s.maker=? AND s.kind=w.kind
				RETURNING id,kind
				""").params(amendment,previous,actor).query(Start.class).optional()
				.orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
						org.springframework.http.HttpStatus.CONFLICT));
		launch(next);
		log(next.id(),actor,"RESUBMIT",null,amendment);
	}

	public void cancel(UUID reference, UUID actor, String reason) {
		var ids = db.sql("""
				SELECT id FROM workflow.requests WHERE reference=? AND (task IS NOT NULL OR status='RETURNED') FOR UPDATE
				""").param(reference).query(UUID.class).list();
		for (var id : ids) {
			stop(id,actor,"CANCEL","CANCELLED",reason);
		}
	}

	void alert(UUID id, UUID actor, boolean escalation, String reason) {
		log(id,actor,escalation ? "ESCALATED" : "REMINDER",null,reason);
		db.sql(escalation ? "UPDATE workflow.requests SET escalated=true WHERE id=?"
				: "UPDATE workflow.requests SET reminded=true WHERE id=?").param(id).update();
	}

	record Due(UUID id, boolean remind, boolean escalate, boolean expired) {}

	// Use durable timestamps, including time spent offline. Concurrent sweepers skip locked decisions.
	public void catchUp() {
		var due = db.sql("""
				SELECT id,NOT reminded AS remind,
				NOT escalated AND clock_timestamp()>=submitted+(deadline-submitted)*0.8 AS escalate,
				clock_timestamp()>=deadline AS expired
				FROM workflow.requests WHERE (task IS NOT NULL OR status='RETURNED')
				AND (deadline<=clock_timestamp()
					OR NOT reminded AND clock_timestamp()>=submitted+(deadline-submitted)*0.5
					OR NOT escalated AND clock_timestamp()>=submitted+(deadline-submitted)*0.8)
				ORDER BY deadline,id LIMIT 100 FOR UPDATE SKIP LOCKED
				""").query(Due.class).list();
		for (var item : due) {
			if (item.remind()) {
				alert(item.id(),null,false,"Half of the review period elapsed");
			}
			if (item.escalate()) {
				alert(item.id(),null,true,"Operations review requested at 80%");
			}
			if (item.expired()) {
				withdraw(item.id(),null,"Review deadline passed");
			}
		}
	}

	void withdraw(UUID id, UUID actor, String reason) {
		String status = actor==null ? "EXPIRED" : "CANCELLED";
		var row = db.sql("SELECT kind,reference FROM workflow.requests WHERE id=?").param(id).query().singleRow();
		var reference = (UUID)row.get("reference");
		switch ((String)row.get("kind")) {
			case "APPOINTMENT" -> db.sql("""
					UPDATE organization.staff_requests SET status=?,comment=? WHERE id=? AND status='PENDING'
					""").params(status,reason,reference).update();
			case "CLOSURE" -> db.sql("""
					UPDATE organization.branch_closures SET decision=?,decision_reason=? WHERE id=? AND decision IS NULL
					""").params(status,reason,reference).update();
			case "DESTINATION","OPERATIONS","OVERRIDE" -> db.sql("""
					UPDATE organization.employee_transfers SET stage=?,version=version+1
					WHERE id=? AND stage IN ('DESTINATION','OPERATIONS','OVERRIDE')
					""").params(status,reference).update();
			case "RECOVERY" -> {
				// The external verification record is immutable. The closed review blocks reuse.
			}
			default -> throw new IllegalStateException("Unknown approval operation");
		}
		stop(id,actor,actor==null ? "EXPIRED" : "CANCEL",status,reason);
	}

	void stop(UUID id, UUID actor, String action, String status, String reason) {
		log(id,actor,action,null,reason);
		var running = db.sql("SELECT instance FROM workflow.requests WHERE id=? AND task IS NOT NULL")
				.param(id).query(String.class).optional();
		running.ifPresent(instance -> engine.getRuntimeService().deleteProcessInstance(instance,status));
		db.sql("""
				UPDATE workflow.requests SET returned_task=coalesce(task,returned_task),task=NULL,
				status=?,owner_id=NULL WHERE id=?
				""").params(status,id).update();
	}

	void log(UUID id, UUID actor, String action, UUID recipient, String reason) {
		db.sql("""
				INSERT INTO workflow.events(request_id,task,node,actor,action,recipient,reason)
				SELECT id,coalesce(task,returned_task),node,?,?,?,? FROM workflow.requests WHERE id=?
				""").params(actor,action,recipient,reason,id).update();
	}

	void complete(UUID id, String instance, String task, String status, String execution, String failure) {
		boolean advance = "PARTIALLY_APPROVED".equals(status);
		engine.getTaskService().complete(task,Map.of("advance",advance));
		var next = engine.getTaskService().createTaskQuery().processInstanceId(instance).singleResult();
		if (advance != (next != null)) {
			throw new IllegalStateException("Unexpected approval stage");
		}
		if (advance) {
			db.sql("""
					UPDATE workflow.requests SET status=?,owner_id=NULL,role='OM',scope=NULL,
					business_version=business_version+1,task=?,node=? WHERE id=?
					""").params(status,next.getId(),next.getTaskDefinitionKey(),id).update();
		} else {
			db.sql("""
					UPDATE workflow.requests SET status=?,owner_id=NULL,task=NULL,execution=?,failure=? WHERE id=?
					""").params(status,execution,failure,id).update();
		}
	}
}
