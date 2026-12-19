package tech.harishr.nexusbank.common.web;

import java.net.URI;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;

public record RequestDiagnostics(UUID correlationId, long start) {

	public static final String HEADER = "X-Correlation-ID";
	private static final Logger LOG = LoggerFactory.getLogger(RequestDiagnostics.class);
	private static final Pattern UUID_FORMAT = Pattern.compile(
			"(?i)[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}");

	public static RequestDiagnostics begin(String header) {
		UUID id = header != null && UUID_FORMAT.matcher(header).matches()
				? UUID.fromString(header) : UUID.randomUUID();
		return new RequestDiagnostics(id, System.nanoTime());
	}

	public ProblemDetail problem(Throwable failure) {
		HttpStatus status = HttpStatus.INTERNAL_SERVER_ERROR;
		if (failure instanceof ErrorResponse error) {
			HttpStatus resolved = HttpStatus.resolve(error.getStatusCode().value());
			if (resolved != null && resolved.isError()) {
				status = resolved;
			}
		}
		else if (failure instanceof HttpMessageNotReadableException) {
			status = HttpStatus.BAD_REQUEST;
		}
		// Never copy an exception message, submitted value or request URL into the response.
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status,
				status.is5xxServerError() ? "The service could not complete the request."
						: "The request could not be accepted.");
		problem.setType(URI.create("/problems/" + status.name().toLowerCase(Locale.ROOT).replace('_', '-')));
		problem.setInstance(URI.create("urn:uuid:" + correlationId));
		problem.setProperty("code", "API_" + status.name());
		problem.setProperty("correlationId", correlationId.toString());
		return problem;
	}

	public void complete(int status) {
		long duration = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
		LOG.atLevel(status >= 500 ? org.slf4j.event.Level.ERROR : org.slf4j.event.Level.INFO)
				.log("HTTP request completed {}", new Completion(correlationId, status, duration));
	}

	record Completion(UUID id, int status, long durationMs) {
	}
}
