package tech.harishr.nexusbank.gateway.identity;

import java.net.URI;
import java.util.List;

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
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@RestController
@Profile("identity")
class CustomerPortal {
	private final WebClient owner;
	private final WebSessionServerOAuth2AuthorizedClientRepository clients;

	CustomerPortal(WebClient.Builder builder, @Value("${CUSTOMER_SERVICE_URL}") String service,
			WebSessionServerOAuth2AuthorizedClientRepository clients) {
		this.owner = builder.baseUrl(service).build();
		this.clients = clients;
	}

	@GetMapping("/")
	ResponseEntity<Void> landing() {
		return ResponseEntity.status(302).location(URI.create("/access")).build();
	}

	@GetMapping(value = "/access", produces = MediaType.TEXT_HTML_VALUE)
	Mono<Resource> page(ServerWebExchange exchange,
			@Value("${CUSTOMER_STATIC:file:./public/}index.html") Resource index) {
		Mono<CsrfToken> csrf = exchange.getRequiredAttribute(CsrfToken.class.getName());
		return csrf.thenReturn(index);
	}

	@GetMapping("/auth/login")
	ResponseEntity<Void> login() {
		return ResponseEntity.status(302).location(URI.create("/oauth2/authorization/customer")).build();
	}

	record Access(String identityCategory, String digitalBankingStatus, List<String> permittedActions, String nextScreen) {
	}

	@GetMapping({"/api/v1/me", "/api/v1/banking-dashboard"})
	Mono<Access> access(OAuth2AuthenticationToken user, ServerWebExchange exchange) {
		return clients.<OAuth2AuthorizedClient>loadAuthorizedClient("customer", user, exchange)
				.switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.UNAUTHORIZED)))
				.flatMap(client -> owner.get().uri("/internal/v1/identity")
						.headers(h -> h.setBearerAuth(client.getAccessToken().getTokenValue()))
						.retrieve().onStatus(status -> status.isError(), response ->
								Mono.just(new ResponseStatusException(response.statusCode())))
						.bodyToMono(Access.class))
				.map(access -> {
					if (!exchange.getRequest().getPath().value().equals("/api/v1/me")
							&& !access.permittedActions().contains("VIEW_BANKING_DASHBOARD")) {
						throw new ResponseStatusException(HttpStatus.FORBIDDEN);
					}
					return access;
				});
	}
}
