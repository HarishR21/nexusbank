package tech.harishr.nexusbank.gateway.identity;

import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;

@RestController
@Profile("employee")
class BranchPortal {
	private final WebClient core;
	private final SessionPortal clients;

	BranchPortal(WebClient.Builder builder, @Value("${CORE_SERVICE_URL}") String service, SessionPortal clients) {
		this.core = builder.baseUrl(service).build();
		this.clients = clients;
	}

	// Browser reads have no Content-Type. Keep them out of the JSON request-body decoder.
	@GetMapping({"/api/v1/staff/approvals", "/api/v1/staff/approvals/{id:[a-fA-F0-9-]+}",
			"/api/v1/staff/requests", "/api/v1/staff/employees", "/api/v1/staff/destinations",
			"/api/v1/staff/transfers", "/api/v1/staff/transfers/{id:[a-fA-F0-9-]+}",
			"/api/v1/branches", "/api/v1/branches/eligible-managers", "/api/v1/branches/{id:[a-fA-F0-9-]+}",
			"/api/v1/branches/{id:[a-fA-F0-9-]+}/closure-checklist"})
	Mono<ResponseEntity<byte[]>> read(OAuth2AuthenticationToken user, ServerWebExchange exchange) {
		return branches(null, user, exchange);
	}

	@RequestMapping(path = {"/api/v1/staff/approvals/{id:[a-fA-F0-9-]+}/{action:revisions|retry}",
			"/api/v1/staff/approvals", "/api/v1/staff/approvals/{id:[a-fA-F0-9-]+}",
			"/api/v1/staff/requests", "/api/v1/staff/employees",
			"/api/v1/staff/destinations", "/api/v1/staff/transfers", "/api/v1/staff/transfers/{id:[a-fA-F0-9-]+}",
			"/api/v1/staff/employees/{id:[a-fA-F0-9-]+}/transfers", "/api/v1/staff/transfers/{id:[a-fA-F0-9-]+}/decision",
			"/api/v1/staff/requests/{id:[a-fA-F0-9-]+}/retry",
			"/api/v1/staff/employees/{id:[a-fA-F0-9-]+}/status", "/api/v1/branches", "/api/v1/branches/eligible-managers",
			"/api/v1/branches/{id:[a-fA-F0-9-]+}", "/api/v1/branches/{id:[a-fA-F0-9-]+}/{action:[a-z-]+}"},
			method = {RequestMethod.POST, RequestMethod.PATCH})
	Mono<ResponseEntity<byte[]>> branches(@RequestBody(required=false) JsonNode body,
			OAuth2AuthenticationToken user, ServerWebExchange exchange) {
		var request = exchange.getRequest();
		String suffix = request.getPath().value().substring("/api/v1".length());
		return clients.bearer(user, exchange).flatMap(token -> {
			var call = core.method(request.getMethod()).uri(builder -> {
				builder.path("/internal/v1" + suffix);
				for (var key : Set.of("page", "city", "status")) {
					if (request.getQueryParams().containsKey(key)) {
						builder.queryParam(key, request.getQueryParams().getFirst(key));
					}
				}
				return builder.build();
			}).headers(h -> h.setBearerAuth(token));
			if (body != null) {
				call.contentType(MediaType.APPLICATION_JSON).bodyValue(body);
			}
			return call.exchangeToMono(response -> response.bodyToMono(byte[].class).defaultIfEmpty(new byte[0])
					.map(bytes -> ResponseEntity.status(response.statusCode())
							.contentType(response.headers().contentType().orElse(MediaType.APPLICATION_JSON)).body(bytes)));
		});
	}
}
