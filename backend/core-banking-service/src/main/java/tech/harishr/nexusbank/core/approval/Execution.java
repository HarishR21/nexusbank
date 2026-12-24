package tech.harishr.nexusbank.core.approval;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Domain services supply the operation and authorize the actor. No public confirmation endpoint. */
@Service
@Profile("employee")
@Transactional
public class Execution {
	enum Mode { AUTOMATIC, CONFIRMATION }
	private final JdbcClient db;

	public Execution(JdbcClient db) {
		this.db = db;
	}

	record State(String execution, int attempt) {}

	private State lock(UUID id, String expected) {
		var state = db.sql("""
				SELECT execution,(SELECT count(*) FROM workflow.execution_attempts a WHERE a.request_id=w.id) AS attempt
				FROM workflow.requests w WHERE id=? AND status='APPROVED' AND task IS NULL FOR UPDATE
				""").param(id).query(State.class).optional().orElseThrow(Execution::conflict);
		if (!Objects.equals(expected,state.execution())) {
			throw conflict();
		}
		return state;
	}

	// Only a confirmed business blocker returns a failure code. Technical exceptions roll back.
	void begin(UUID id, UUID actor, Mode mode, Supplier<String> automatic) {
		var state = lock(id,null);
		if (mode==Mode.CONFIRMATION) {
			record(id,actor,state,"AWAITING_CONFIRMATION",null,null);
		} else {
			finish(id,actor,state,null,automatic.get());
		}
	}

	String retry(UUID id, UUID actor, int attempt, String reason, Supplier<String> revalidate) {
		var state = lock(id,"FAILED");
		if (attempt<1 || attempt!=state.attempt() || reason==null || reason.isBlank()) {
			throw conflict();
		}
		return finish(id,actor,state,reason,revalidate.get());
	}

	public void confirmClosure(UUID reference, UUID actor, String reason, Runnable close) {
		var id = db.sql("""
				SELECT id FROM workflow.requests WHERE reference=? AND kind='CLOSURE' AND status='APPROVED'
				""").param(reference).query(UUID.class).optional();
		if (id.isEmpty()) {
			// Closures approved before workflow adoption already have a locked domain decision.
			close.run();
			return;
		}
		confirm(id.get(),actor,reason,close);
	}

	void confirm(UUID id, UUID actor, String reason, Runnable operation) {
		var state = lock(id,"AWAITING_CONFIRMATION");
		operation.run();
		finish(id,actor,state,reason,null);
	}

	private String finish(UUID id, UUID actor, State state, String reason, String failure) {
		String outcome = failure==null ? "EXECUTED" : "FAILED";
		record(id,actor,state,outcome,failure,reason);
		return outcome;
	}

	private void record(UUID id, UUID actor, State state, String outcome, String failure, String reason) {
		db.sql("""
				INSERT INTO workflow.execution_attempts(request_id,attempt,actor,outcome,failure,reason)
				VALUES (?,?,?,?,?,?)
				""").params(id,state.attempt()+1,actor,outcome,failure,reason).update();
		db.sql("UPDATE workflow.requests SET execution=?,failure=? WHERE id=?")
				.params(outcome,failure,id).update();
	}

	private static ResponseStatusException conflict() {
		return new ResponseStatusException(HttpStatus.CONFLICT);
	}
}
