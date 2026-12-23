package tech.harishr.nexusbank.core.verification;

import java.time.Instant;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

@Repository
class ChallengeStore {
	private final JdbcClient db;

	ChallengeStore(JdbcClient db) {
		this.db = db;
	}

	record Challenge(UUID id, PaymentInstruction instruction, Instant issued, Instant expires, int attempts) {}

	PaymentInstruction instruction(UUID customer, UUID operation, String action) {
		var current = PaymentInstruction.lock(db, operation, customer);
		if (!current.action().equals(action)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT);
		}
		return current;
	}

	Challenge current(UUID customer, UUID challenge) {
		var operation = db.sql("SELECT operation_id FROM payments.transaction_challenges WHERE id=? AND customer_id=?")
				.params(challenge, customer).query(UUID.class).optional()
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
		var locked = PaymentInstruction.lock(db, operation, customer);
		return db.sql("""
				SELECT c.*, c.expires_at <= clock_timestamp() AS expired
				FROM payments.transaction_challenges c JOIN payments.pending_instructions p ON c.operation_id=p.id
				WHERE c.id=? AND c.customer_id=? AND c.revision=p.revision AND c.action=p.action
				AND c.destination=p.destination AND c.amount IS NOT DISTINCT FROM p.amount
				AND c.source_account IS NOT DISTINCT FROM p.source_account
				AND c.verified_at IS NULL AND c.superseded_at IS NULL FOR UPDATE OF c
				""").params(challenge, customer).query((row, index) -> {
					if (row.getBoolean("expired")) {
						throw new ResponseStatusException(HttpStatus.GONE);
					}
					return new Challenge(challenge, locked, row.getTimestamp("issued_at").toInstant(),
							row.getTimestamp("expires_at").toInstant(), row.getInt("attempts"));
				}).optional().orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT));
	}

	Challenge issue(PaymentInstruction instruction) {
		// Serialize generation across different operations for the same customer.
		db.sql("SELECT pg_advisory_xact_lock(hashtextextended(?, 65))")
				.param(instruction.customer().toString()).query((rs, n) -> true).single();
		boolean limited = db.sql("""
				SELECT count(*) >= 3 OR coalesce(max(issued_at) > clock_timestamp() - interval '30 seconds', false)
				FROM payments.transaction_challenges
				WHERE customer_id=? AND issued_at>clock_timestamp() - interval '5 minutes'
				""").param(instruction.customer()).query(Boolean.class).single();
		if (limited) {
			throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
		}
		if (db.sql("""
				SELECT EXISTS(SELECT 1 FROM payments.transaction_challenges WHERE operation_id=?
				AND superseded_at IS NULL AND (consumed_at IS NOT NULL OR
				(verified_at IS NOT NULL AND revision=? AND expires_at>clock_timestamp())))
				""").params(instruction.id(), instruction.revision()).query(Boolean.class).single()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT);
		}
		db.sql("""
				UPDATE payments.transaction_challenges SET superseded_at=clock_timestamp()
				WHERE operation_id=? AND superseded_at IS NULL
				""").param(instruction.id()).update();
		var id = UUID.randomUUID();
		return db.sql("""
				INSERT INTO payments.transaction_challenges
				(id,operation_id,revision,customer_id,action,source_account,amount,destination,issued_at,expires_at)
				SELECT ?,id,revision,customer_id,action,source_account,amount,destination,
				statement_timestamp(),statement_timestamp()+interval '3 minutes'
				FROM payments.pending_instructions WHERE id=? RETURNING issued_at,expires_at
				""").params(id, instruction.id()).query((row, index) -> new Challenge(id, instruction,
						row.getTimestamp(1).toInstant(), row.getTimestamp(2).toInstant(), 0)).single();
	}

	void attempt(UUID challenge, boolean accepted) {
		int changed = db.sql("""
				UPDATE payments.transaction_challenges SET attempts=attempts+1,
				verified_at=CASE WHEN ? THEN clock_timestamp() ELSE NULL END
				WHERE id=? AND attempts<5 AND expires_at>clock_timestamp()
				AND verified_at IS NULL AND superseded_at IS NULL
				""").params(accepted, challenge).update();
		if (changed != 1) {
			throw new ResponseStatusException(HttpStatus.GONE);
		}
	}
}
