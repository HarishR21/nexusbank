package tech.harishr.nexusbank.core.verification;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

record PaymentInstruction(UUID id, UUID customer, String action, UUID source, BigDecimal amount,
		String destination, long revision) {
	static PaymentInstruction lock(JdbcClient db, UUID id, UUID customer) {
		return db.sql("""
				SELECT * FROM payments.pending_instructions
				WHERE id=? AND customer_id=? AND pending FOR UPDATE
				""").params(id, customer).query((row, index) -> new PaymentInstruction(id, customer,
						row.getString("action"), row.getObject("source_account", UUID.class),
						row.getBigDecimal("amount"), row.getString("destination"), row.getLong("revision")))
				.optional().orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
	}

	String maskedDestination() {
		return "••••" + destination.substring(destination.length() - 4);
	}
}
