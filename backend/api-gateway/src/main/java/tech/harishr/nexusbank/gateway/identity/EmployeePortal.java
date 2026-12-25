package tech.harishr.nexusbank.gateway.identity;

import java.net.URI;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.web.server.WebSessionServerOAuth2AuthorizedClientRepository;
import org.springframework.security.web.server.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@RestController
@Profile("employee")
class EmployeePortal {
	private final WebClient core;
	private final WebSessionServerOAuth2AuthorizedClientRepository clients;

	EmployeePortal(WebClient.Builder builder, @Value("${CORE_SERVICE_URL}") String service,
			WebSessionServerOAuth2AuthorizedClientRepository clients) {
		core = builder.baseUrl(service).build();
		this.clients = clients;
	}

	@GetMapping({"/", "/auth/login"})
	ResponseEntity<Void> login() {
		return redirect("/oauth2/authorization/employee");
	}

	private ResponseEntity<Void> redirect(String path) {
		return ResponseEntity.status(302).location(URI.create(path)).build();
	}

	private Mono<String> bearer(OAuth2AuthenticationToken user, ServerWebExchange exchange) {
		return clients.<OAuth2AuthorizedClient>loadAuthorizedClient("employee", user, exchange)
				.switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.UNAUTHORIZED)))
				.map(client -> client.getAccessToken().getTokenValue());
	}

	record Access(String employeeNumber, String role, UUID branchId) {}

	@GetMapping("/api/v1/me")
	Mono<Access> access(OAuth2AuthenticationToken user, ServerWebExchange exchange) {
		return bearer(user, exchange).flatMap(token -> core.get().uri("/internal/v1/identity")
				.headers(h -> h.setBearerAuth(token)).retrieve()
				.onStatus(s -> s.isError(), r -> Mono.just(new ResponseStatusException(r.statusCode())))
				.bodyToMono(Access.class)).switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN)));
	}

	@GetMapping(value = "/access", produces = MediaType.TEXT_HTML_VALUE)
	Mono<Resource> page(ServerWebExchange exchange,
			@Value("${EMPLOYEE_STATIC}index.html") Resource index) {
		Mono<CsrfToken> csrf = exchange.getRequiredAttribute(CsrfToken.class.getName());
		return csrf.thenReturn(index);
	}

	@PostMapping("/api/v1/staff-recoveries/{id}/approve")
	Mono<ResponseEntity<Void>> approve(@PathVariable UUID id, OAuth2AuthenticationToken user, ServerWebExchange exchange) {
		return bearer(user, exchange).flatMap(token -> core.post().uri("/internal/v1/staff-recoveries/{id}/approve", id)
				.headers(h -> h.setBearerAuth(token)).retrieve()
				.onStatus(s -> s.isError(), r -> Mono.just(new ResponseStatusException(r.statusCode())))
				.toBodilessEntity().map(response -> ResponseEntity.noContent().build()));
	}
}
