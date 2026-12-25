package tech.harishr.nexusbank.gateway.identity;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@RestController
@Profile("identity")
@RequestMapping("/api/v1/transaction-challenges")
class TransactionPortal {
	private final WebClient core;
	private final SessionPortal sessions;

	TransactionPortal(WebClient.Builder builder, SessionPortal sessions,
			@Value("${CORE_SERVICE_URL:http://127.0.0.1:8081}") String url) {
		core = builder.baseUrl(url).build();
		this.sessions = sessions;
	}

	record Instruction(UUID operationId, String action) {}
	record Verification(String code) {
		@Override
		public String toString() {
			return "Verification[redacted]";
		}
	}

	@PostMapping
	Mono<ResponseEntity<byte[]>> issue(Authentication user, ServerWebExchange exchange,
			@RequestBody Instruction instruction) {
		return post(user, exchange, "", instruction);
	}

	@PostMapping("/{id}/resend")
	Mono<ResponseEntity<byte[]>> resend(Authentication user, ServerWebExchange exchange, @PathVariable UUID id) {
		return post(user, exchange, "/" + id + "/resend", java.util.Map.of());
	}

	@PostMapping("/{id}/verify")
	Mono<ResponseEntity<byte[]>> verify(Authentication user, ServerWebExchange exchange, @PathVariable UUID id,
			@RequestBody Verification verification) {
		return post(user, exchange, "/" + id + "/verify", verification);
	}

	private Mono<ResponseEntity<byte[]>> post(Authentication user, ServerWebExchange exchange, String path, Object body) {
		return sessions.bearer(user, exchange).flatMap(token -> core.post()
				.uri("/internal/v1/transaction-challenges" + path).headers(h -> h.setBearerAuth(token))
				.bodyValue(body).retrieve()
				.onStatus(s -> s.isError(), r -> Mono.just(new ResponseStatusException(r.statusCode())))
				.toEntity(byte[].class).map(r -> ResponseEntity.status(r.getStatusCode())
						.contentType(MediaType.APPLICATION_JSON).body(r.getBody())));
	}
}
