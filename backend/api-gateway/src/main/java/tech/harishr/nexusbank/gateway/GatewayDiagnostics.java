package tech.harishr.nexusbank.gateway;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.ErrorResponse;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.WebFilter;
import reactor.core.publisher.Mono;
import tech.harishr.nexusbank.common.web.RequestDiagnostics;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class GatewayDiagnostics {

	@Bean
	@Order(-100)
	WebFilter diagnosticsFilter(JsonMapper mapper) {
		return (exchange, chain) -> {
			var headers = exchange.getRequest().getHeaders().get(RequestDiagnostics.HEADER);
			var diagnostics = RequestDiagnostics.begin(headers != null && headers.size() == 1 ? headers.getFirst() : null);
			var response = exchange.getResponse();
			response.getHeaders().set(RequestDiagnostics.HEADER, diagnostics.correlationId().toString());
			response.beforeCommit(() -> {
				var status = response.getStatusCode();
				diagnostics.complete(status == null ? 200 : status.value());
				return Mono.empty();
			});
			return chain.filter(exchange)
					.contextWrite(context -> context.put(RequestDiagnostics.class, diagnostics))
					.onErrorResume(Exception.class, failure -> {
						if (response.isCommitted()) {
							return Mono.error(failure);
						}
						var problem = diagnostics.problem(failure);
						response.setStatusCode(HttpStatus.valueOf(problem.getStatus()));
						if (failure instanceof ErrorResponse error) {
							response.getHeaders().putAll(error.getHeaders());
						}
						response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
						var buffer = response.bufferFactory().wrap(mapper.writeValueAsBytes(problem));
						return response.writeWith(Mono.just(buffer));
					});
		};
	}

	@Bean
	WebClient.Builder internalWebClient() {
		return WebClient.builder().filter((request, next) -> Mono.deferContextual(context -> {
			if (!context.hasKey(RequestDiagnostics.class)) {
				return next.exchange(request);
			}
			RequestDiagnostics diagnostics = context.get(RequestDiagnostics.class);
			return next.exchange(ClientRequest.from(request)
					.headers(headers -> headers.set(RequestDiagnostics.HEADER, diagnostics.correlationId().toString()))
					.build());
		}));
	}
}
