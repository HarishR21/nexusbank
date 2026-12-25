package tech.harishr.nexusbank.gateway.identity;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.security.oauth2.client.ReactiveOAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.registration.ReactiveClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultReactiveOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.web.server.WebSessionServerOAuth2AuthorizedClientRepository;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import org.springframework.web.server.WebSession;
import reactor.core.publisher.Mono;

@RestController
@Profile({"identity", "employee"})
class SessionPortal implements WebFilter {
	@Override
	public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
		if (exchange.getRequest().getPath().value().startsWith("/api/v1/")) {
			exchange.getResponse().beforeCommit(() -> {
				if (HttpStatus.UNAUTHORIZED.equals(exchange.getResponse().getStatusCode())) {
					return exchange.getSession().filter(WebSession::isStarted).flatMap(WebSession::invalidate);
				}
				return Mono.empty();
			});
		}
		return chain.filter(exchange);
	}

	private final DefaultReactiveOAuth2AuthorizedClientManager manager;
	private final String registration;
	private final WebClient owner;
	private final WebClient provider;
	private final WebSessionServerOAuth2AuthorizedClientRepository clients;

	SessionPortal(ReactiveClientRegistrationRepository registrations,
			WebSessionServerOAuth2AuthorizedClientRepository clients, WebClient.Builder builder,
			@Value("${portal.registration:customer}") String registration,
			@Value("${CUSTOMER_SERVICE_URL:}") String customer, @Value("${CORE_SERVICE_URL:}") String core) {
		this.registration = registration;
		this.clients = clients;
		this.provider = builder.clone().build();
		this.owner = builder.baseUrl("employee".equals(registration) ? core : customer).build();
		manager = new DefaultReactiveOAuth2AuthorizedClientManager(registrations, clients);
		manager.setAuthorizedClientProvider(ReactiveOAuth2AuthorizedClientProviderBuilder.builder().refreshToken().build());
	}

	Mono<String> bearer(Authentication user, ServerWebExchange exchange) {
		var request = OAuth2AuthorizeRequest.withClientRegistrationId(registration).principal(user)
				.attribute(ServerWebExchange.class.getName(), exchange).build();
		return manager.authorize(request).map(client -> client.getAccessToken().getTokenValue())
				.onErrorMap(org.springframework.security.oauth2.core.OAuth2AuthorizationException.class,
						error -> new ResponseStatusException(HttpStatus.UNAUTHORIZED))
				.switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.UNAUTHORIZED)));
	}

	private Mono<byte[]> forward(Authentication user, ServerWebExchange exchange, WebClient.RequestHeadersSpec<?> request) {
		return bearer(user, exchange).flatMap(token -> request.headers(h -> h.setBearerAuth(token)).retrieve()
				.onStatus(status -> status.isError(), r -> Mono.just(new ResponseStatusException(r.statusCode())))
				.bodyToMono(byte[].class));
	}

	@GetMapping(value = "/api/v1/me/sessions/status", produces = MediaType.APPLICATION_JSON_VALUE)
	Mono<byte[]> status(Authentication user, ServerWebExchange exchange) {
		return forward(user, exchange, owner.get().uri("/internal/v1/identity/sessions/status"));
	}

	@GetMapping(value = "/api/v1/me/sessions", produces = MediaType.APPLICATION_JSON_VALUE)
	Mono<byte[]> devices(Authentication user, ServerWebExchange exchange) {
		return forward(user, exchange, owner.get().uri("/internal/v1/identity/sessions"));
	}

	@GetMapping(value = "/api/v1/me/login-history", produces = MediaType.APPLICATION_JSON_VALUE)
	Mono<byte[]> history(Authentication user, ServerWebExchange exchange, @RequestParam(required = false) UUID cursor) {
		return forward(user, exchange, owner.get().uri(b -> b.path("/internal/v1/identity/login-history")
				.queryParamIfPresent("cursor", java.util.Optional.ofNullable(cursor)).build()));
	}

	@DeleteMapping("/api/v1/me/sessions/{reference}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	Mono<Void> revoke(Authentication user, ServerWebExchange exchange, @PathVariable UUID reference) {
		return forward(user, exchange, owner.delete().uri("/internal/v1/identity/sessions/{id}", reference)).then();
	}

	Mono<Void> logout(Authentication user, ServerWebExchange exchange) {
		if (user == null || !user.isAuthenticated()) {
			return Mono.empty();
		}
		return forward(user, exchange, owner.delete().uri("/internal/v1/identity/sessions/current"))
				.then(Mono.defer(() -> clients.<OAuth2AuthorizedClient>loadAuthorizedClient(registration,user,exchange)))
				.filter(client -> client.getRefreshToken()!=null)
				.flatMap(client -> {
					var config = client.getClientRegistration();
					String url = config.getProviderDetails().getTokenUri().replaceFirst("/token$","/logout");
					return provider.post().uri(url).headers(h -> h.setBasicAuth(config.getClientId(),config.getClientSecret()))
							.body(BodyInserters.fromFormData("refresh_token",client.getRefreshToken().getTokenValue()))
							.retrieve().toBodilessEntity().timeout(java.time.Duration.ofSeconds(5)).then()
							.onErrorResume(error -> {
								// Never keep the local browser session alive because the provider is unavailable.
								System.getLogger(SessionPortal.class.getName()).log(System.Logger.Level.WARNING,
										"Provider sign-out could not be confirmed");
								return Mono.empty();
							});
				});
	}
}
