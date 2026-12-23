package tech.harishr.nexusbank.core.verification;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Profile("identity & !employee")
@RequestMapping("/internal/v1/transaction-challenges")
class TransactionChallenges {
	private final RestClient customers;
	private final ChallengeStore store;
	private final TransactionCodes codes;

	TransactionChallenges(RestClient.Builder builder, @Value("${CUSTOMER_SERVICE_URL}") String url,
			ChallengeStore store, TransactionCodes codes) {
		customers = builder.baseUrl(url).build();
		this.store = store;
		this.codes = codes;
	}

	record Owner(UUID customerId, String email) {}
	record Request(UUID operationId, String action) {}
	record Submission(String code) {
		@Override
		public String toString() {
			return "Submission[redacted]";
		}
	}
	record Receipt(UUID challengeId, UUID operationId, String action, BigDecimal amount, String destination,
			Instant expiresAt, Instant resendAt) {}
	record Outcome(UUID operationId, boolean verified, int attemptsRemaining) {}

	private Owner owner(Jwt token) {
		if (!"customer-portal".equals(token.getClaimAsString("azp"))) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		try {
			var owner = customers.get().uri("/internal/v1/identity/payment-owner")
					.headers(h -> h.setBearerAuth(token.getTokenValue())).retrieve().body(Owner.class);
			if (owner == null || owner.customerId() == null || owner.email() == null) {
				throw new ResponseStatusException(HttpStatus.FORBIDDEN);
			}
			return owner;
		} catch (HttpClientErrorException denied) {
			throw new ResponseStatusException(denied.getStatusCode());
		} catch (RestClientException unavailable) {
			throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
		}
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Transactional
	public Receipt issue(@AuthenticationPrincipal Jwt token, @RequestBody Request request) {
		if (request.operationId() == null || request.action() == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
		}
		var actor = owner(token);
		return send(actor, store.instruction(actor.customerId(), request.operationId(), request.action()), null);
	}

	@PostMapping("/{id}/resend")
	@ResponseStatus(HttpStatus.ACCEPTED)
	@Transactional
	public Receipt resend(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
		var actor = owner(token);
		return send(actor, store.current(actor.customerId(), id).instruction(), id);
	}

	private Receipt send(Owner owner, PaymentInstruction instruction, UUID previous) {
		var challenge = store.issue(instruction);
		codes.send(challenge, owner.email(), previous);
		return new Receipt(challenge.id(), instruction.id(), instruction.action(), instruction.amount(),
				instruction.maskedDestination(), challenge.expires(), challenge.issued().plusSeconds(30));
	}

	@PostMapping("/{id}/verify")
	@Transactional
	public Outcome verify(@AuthenticationPrincipal Jwt token, @PathVariable UUID id, @RequestBody Submission input) {
		if (input.code() == null || !input.code().matches("[0-9]{6}")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
		}
		var challenge = store.current(owner(token).customerId(), id);
		if (challenge.attempts() >= 5) {
			throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
		}
		boolean verified = codes.matches(challenge, input.code());
		store.attempt(id, verified);
		return new Outcome(challenge.instruction().id(), verified, verified ? 0 : 4 - challenge.attempts());
	}
}
