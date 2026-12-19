package tech.harishr.nexusbank.common.web;

import java.util.LinkedHashMap;
import java.util.Map;

import ch.qos.logback.classic.spi.ILoggingEvent;
import org.springframework.boot.logging.structured.StructuredLogFormatter;
import org.springframework.core.env.Environment;
import tools.jackson.databind.json.JsonMapper;

public final class SafeLogFormatter implements StructuredLogFormatter<ILoggingEvent> {

	private final JsonMapper mapper = JsonMapper.builder().build();
	private final String service;
	private final String environment;

	public SafeLogFormatter(Environment settings) {
		service = settings.getRequiredProperty("spring.application.name");
		environment = settings.getProperty("spring.profiles.active", "default");
	}

	@Override
	public String format(ILoggingEvent event) {
		Map<String, Object> fields = new LinkedHashMap<>();
		fields.put("timestamp", event.getInstant().toString());
		fields.put("service", service);
		fields.put("environment", environment);
		fields.put("level", event.getLevel().toString());
		fields.put("logger", event.getLoggerName());
		// Only typed, allowlisted values cross the logging boundary. Never serialize arbitrary
		// arguments, MDC entries, request data or throwable messages.
		Object[] args = event.getArgumentArray();
		if (args != null && args.length == 1 && args[0] instanceof RequestDiagnostics.Completion request) {
			fields.put("event", "http.request");
			fields.put("message", "HTTP request completed");
			fields.put("correlationId", request.id().toString());
			fields.put("status", request.status());
			fields.put("durationMs", request.durationMs());
		}
		else {
			fields.put("event", "application.log");
			fields.put("message", "[redacted]");
			if (event.getThrowableProxy() != null) {
				fields.put("exception", event.getThrowableProxy().getClassName());
			}
		}
		return mapper.writeValueAsString(fields) + System.lineSeparator();
	}
}
