package tech.harishr.nexusbank.common.web;

import java.io.IOException;
import java.util.Collections;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class MvcDiagnostics extends OncePerRequestFilter {

	private static final String KEY = RequestDiagnostics.class.getName();

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		var headers = Collections.list(request.getHeaders(RequestDiagnostics.HEADER));
		var diagnostics = RequestDiagnostics.begin(headers.size() == 1 ? headers.getFirst() : null);
		request.setAttribute(KEY, diagnostics);
		response.setHeader(RequestDiagnostics.HEADER, diagnostics.correlationId().toString());
		try {
			chain.doFilter(request, response);
		}
		finally {
			diagnostics.complete(response.getStatus());
		}
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ProblemDetail> handle(Exception failure, HttpServletRequest request) {
		var diagnostics = (RequestDiagnostics) request.getAttribute(KEY);
		ProblemDetail problem = diagnostics.problem(failure);
		var response = ResponseEntity.status(problem.getStatus());
		if (failure instanceof ErrorResponse error) {
			response.headers(error.getHeaders());
		}
		return response.contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem);
	}

	@Bean
	RestClient.Builder internalRestClient() {
		return RestClient.builder().requestInterceptor((request, body, execution) -> {
			var attributes = RequestContextHolder.getRequestAttributes();
			if (attributes != null && attributes.getAttribute(KEY, RequestAttributes.SCOPE_REQUEST)
					instanceof RequestDiagnostics diagnostics) {
				request.getHeaders().set(RequestDiagnostics.HEADER, diagnostics.correlationId().toString());
			}
			return execution.execute(request, body);
		});
	}
}
