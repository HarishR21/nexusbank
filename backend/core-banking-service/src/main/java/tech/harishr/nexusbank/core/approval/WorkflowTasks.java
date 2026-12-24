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
	}

	record Start(UUID id, String kind) {}

	public void open(UUID reference) {
		var created = db.sql("""
				INSERT INTO workflow.requests(reference,revision,kind,maker,requester,branch,subject,evidence,
				submitted,deadline,role,scope,business_version)
				SELECT s.* FROM workflow.sources s WHERE (?::uuid IS NULL OR s.reference=?) AND NOT EXISTS
				(SELECT FROM workflow.requests w WHERE w.reference=s.reference AND w.revision=s.revision)
				ORDER BY s.reference ON CONFLICT DO NOTHING RETURNING id,kind
				""").params(reference,reference).query(Start.class).list();
		for (var start : created) {
			String key = "DESTINATION".equals(start.kind()) ? "transfer" : "review";
			var process = engine.getRuntimeService().startProcessInstanceByKey(key,start.id().toString());
			var task = engine.getTaskService().createTaskQuery().processInstanceId(process.getId()).singleResult();
			db.sql("UPDATE workflow.requests SET definition=?,instance=?,task=?,node=? WHERE id=?")
					.params(process.getProcessDefinitionId(),process.getId(),task.getId(),task.getTaskDefinitionKey(),
							start.id()).update();
		}
	}

	public void cancel(UUID reference, UUID actor, String reason) {
		var ids = db.sql("""
				SELECT id FROM workflow.requests WHERE reference=? AND task IS NOT NULL FOR UPDATE
				""").param(reference).query(UUID.class).list();
		for (var id : ids) {
			log(id,actor,"CANCEL",null,reason);
			String instance = db.sql("""
					UPDATE workflow.requests SET task=NULL,status='CANCELLED',owner_id=NULL WHERE id=? RETURNING instance
					""").param(id).query(String.class).single();
			engine.getRuntimeService().deleteProcessInstance(instance,"Cancelled by maker");
		}
	}

	void log(UUID id, UUID actor, String action, UUID recipient, String reason) {
		db.sql("""
				INSERT INTO workflow.events(request_id,task,node,actor,action,recipient,reason)
				SELECT id,task,node,?,?,?,? FROM workflow.requests WHERE id=?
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
