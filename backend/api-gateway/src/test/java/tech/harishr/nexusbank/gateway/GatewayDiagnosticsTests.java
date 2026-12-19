package tech.harishr.nexusbank.gateway;

import java.util.UUID;

import io.micrometer.core.instrument.MeterRegistry;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import tech.harishr.nexusbank.common.web.RequestDiagnostics;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(GatewayDiagnosticsTests.Probe.class)
@ExtendWith(OutputCaptureExtension.class)
class GatewayDiagnosticsTests {

	record Input(@Positive int amount) {
	}

	@RestController
	static class Probe {

		@PostMapping("/validate")
		void validate(@Valid @RequestBody Input input) {
		}

		@Autowired
		private WebClient.Builder builder;

		@GetMapping("/relay")
		Mono<String> relay() {
			return builder.clone().exchangeFunction(request -> Mono.just(ClientResponse.create(HttpStatus.OK)
					.body(request.headers().getFirst(RequestDiagnostics.HEADER)).build())).build()
					.get().uri("http://internal/probe").retrieve().bodyToMono(String.class);
		}

		@GetMapping("/fail")
		void fail() {
			throw new IllegalStateException("synthetic-secret");
		}
	}

	@Test
	void requestDiagnostics(@Autowired Environment environment, @Autowired MeterRegistry registry,
			@Autowired JsonMapper mapper, CapturedOutput output) {
		var client = WebTestClient.bindToServer()
				.baseUrl("http://127.0.0.1:" + environment.getRequiredProperty("local.server.port")).build();
		String id = UUID.randomUUID().toString();
		client.get().uri("/relay").header(RequestDiagnostics.HEADER, id).exchange()
				.expectStatus().isOk().expectHeader().valueEquals(RequestDiagnostics.HEADER, id)
				.expectBody(String.class).isEqualTo(id);
		client.post().uri("/validate").contentType(MediaType.APPLICATION_JSON)
				.header(RequestDiagnostics.HEADER, id).bodyValue(new Input(-1)).exchange()
				.expectStatus().isBadRequest().expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
				.expectBody().jsonPath("$.correlationId").isEqualTo(id).jsonPath("$.code").isEqualTo("API_BAD_REQUEST");
		client.get().uri("/fail?token=synthetic-secret").header(RequestDiagnostics.HEADER, "synthetic-secret")
				.exchange().expectStatus().is5xxServerError().expectBody(String.class)
				.value(body -> assertThat(body).contains("API_INTERNAL_SERVER_ERROR").doesNotContain("synthetic-secret"));
		client.get().uri("/actuator/metrics").exchange().expectStatus().isNotFound()
				.expectBody().jsonPath("$.status").isEqualTo(404);
		client.get().uri("/actuator/health").exchange().expectStatus().isOk();
		var timer = registry.get("http.server.requests").tag("uri", "/relay").timer();
		assertThat(timer.count()).isPositive();
		assertThat(timer.totalTime(java.util.concurrent.TimeUnit.NANOSECONDS)).isPositive();
		assertThat(output.getAll()).doesNotContain("synthetic-secret");
		var events = output.getAll().lines().filter(line -> line.contains(id))
				.map(mapper::readTree).toList();
		assertThat(events).extracting(event -> event.path("status").asInt()).contains(200, 400);
		assertThat(events).allMatch(event -> event.has("durationMs") && event.has("environment")
				&& event.path("service").asString().equals("api-gateway"));
	}
}
