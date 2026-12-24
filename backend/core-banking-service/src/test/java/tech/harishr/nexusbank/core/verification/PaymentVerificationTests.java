package tech.harishr.nexusbank.core.verification;

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class PaymentVerificationTests {
	@Autowired
	private JdbcClient db;
	@Autowired
	private TransactionTemplate transactions;
	@Autowired
	private ChallengeStore store;
	@Autowired
	private PaymentAuthorizations authorizations;
	private final UUID owner = UUID.randomUUID();
	private final UUID operation = UUID.randomUUID();

	private UUID issue() {
		db.sql("""
				INSERT INTO payments.pending_instructions(id,customer_id,action,source_account,amount,destination)
				VALUES (?,?,'TRANSFER',?,100.00,'TEST1234')
				""").params(operation, owner, UUID.randomUUID()).update();
		return store.issue(store.instruction(owner, operation, "TRANSFER")).id();
	}

	@Test
	void separateVerificationFromConsumption() {
		var id = issue();
		store.attempt(id, true);
		authorizations.consume(owner, operation, id);
		assertThatThrownBy(() -> authorizations.consume(owner, operation, id))
				.isInstanceOf(ResponseStatusException.class);
	}

	@Test
	void changingAndRestoringAmountStillRequiresNewVerification() {
		var id = issue();
		store.attempt(id,true);
		db.sql("UPDATE payments.pending_instructions SET amount=150 WHERE id=?").param(operation).update();
		db.sql("UPDATE payments.pending_instructions SET amount=100 WHERE id=?").param(operation).update();
		assertThatThrownBy(() -> authorizations.consume(owner,operation,id))
				.isInstanceOf(ResponseStatusException.class);
	}

	@Test
	void verifiedChallengeCannotBeConsumedAfterExpiry() {
		var id = issue();
		store.attempt(id,true);
		db.sql("UPDATE payments.transaction_challenges SET expires_at=clock_timestamp() WHERE id=?").param(id).update();
		assertThatThrownBy(() -> authorizations.consume(owner,operation,id))
				.isInstanceOf(ResponseStatusException.class);
	}

	@Test
	@Transactional(propagation=Propagation.NOT_SUPPORTED)
	void rolledBackProofCanBeConsumedByExactlyOneConcurrentSubmission() throws Exception {
		var id = transactions.execute(tx -> {
			var challenge = issue();
			store.attempt(challenge,true);
			return challenge;
		});
		transactions.executeWithoutResult(tx -> {
			authorizations.consume(owner,operation,id);
			tx.setRollbackOnly();
		});
		var start = new CyclicBarrier(2);
		Callable<Integer> submit = () -> {
			start.await(10,TimeUnit.SECONDS);
			try {
				transactions.executeWithoutResult(tx -> authorizations.consume(owner,operation,id));
				return 200;
			} catch (ResponseStatusException error) {
				return error.getStatusCode().value();
			}
		};
		try (var workers = Executors.newFixedThreadPool(2)) {
			var first = workers.submit(submit);
			var second = workers.submit(submit);
			assertThat(java.util.List.of(first.get(20,TimeUnit.SECONDS),second.get(20,TimeUnit.SECONDS)))
					.containsExactlyInAnyOrder(200,409);
		}
	}

	@Test
	void rejectDestinationChangeAfterVerification() {
		var id = issue();
		store.attempt(id, true);
		db.sql("UPDATE payments.pending_instructions SET destination='TEST5678' WHERE id=?").param(operation).update();
		assertThatThrownBy(() -> authorizations.consume(owner, operation, id))
				.isInstanceOf(ResponseStatusException.class);
	}

	@Test
	void blockWrongOwnerAndExhaustedChallenge() {
		var id = issue();
		assertThatThrownBy(() -> store.current(UUID.randomUUID(), id)).isInstanceOf(ResponseStatusException.class);
		for (int i = 0; i < 5; i++) {
			store.attempt(id, false);
		}
		assertThat(store.current(owner, id).attempts()).isEqualTo(5);
		assertThatThrownBy(() -> store.attempt(id, true)).isInstanceOf(ResponseStatusException.class);
	}

	@Test
	void rejectExpiryEvenIfRedisStillHasState() {
		var id = issue();
		db.sql("UPDATE payments.transaction_challenges SET expires_at=clock_timestamp() WHERE id=?").param(id).update();
		assertThatThrownBy(() -> store.current(owner, id)).isInstanceOfSatisfying(ResponseStatusException.class,
				error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.GONE));
	}
}
