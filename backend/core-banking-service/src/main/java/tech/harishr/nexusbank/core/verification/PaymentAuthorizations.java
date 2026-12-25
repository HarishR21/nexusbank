package tech.harishr.nexusbank.core.verification;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PaymentAuthorizations {
	private final JdbcClient db;

	public PaymentAuthorizations(JdbcClient db) {
		this.db = db;
	}

	// The caller must execute the locked instruction in this same transaction.
	@Transactional(propagation = Propagation.MANDATORY)
	public void consume(UUID customer, UUID operation, UUID challenge) {
		PaymentInstruction.lock(db, operation, customer);
		int consumed = db.sql("""
				UPDATE payments.transaction_challenges c SET consumed_at=clock_timestamp()
				FROM payments.pending_instructions p
				WHERE c.id=? AND p.id=? AND p.customer_id=? AND p.pending
				AND c.operation_id=p.id AND c.customer_id=p.customer_id AND c.revision=p.revision
				AND c.action=p.action AND c.destination=p.destination
				AND c.amount IS NOT DISTINCT FROM p.amount AND c.source_account IS NOT DISTINCT FROM p.source_account
				AND c.verified_at IS NOT NULL AND c.expires_at>clock_timestamp()
				AND c.consumed_at IS NULL AND c.superseded_at IS NULL
				""").params(challenge, operation, customer).update();
		if (consumed != 1) {
			throw new ResponseStatusException(HttpStatus.CONFLICT);
		}
	}
}
