package tech.harishr.nexusbank.common.web;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MvcDiagnosticsTests {

	private final MvcDiagnostics diagnostics = new MvcDiagnostics();
	private final RestClient.Builder client = diagnostics.internalRestClient();
	private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new Probe())
			.setControllerAdvice(diagnostics).addFilters(diagnostics).build();

	@RestController
	class Probe {
		@PostMapping("/number")
		int number(@RequestBody int number) {
			return number;
		}

		@GetMapping("/fail")
		void fail() {
			throw new IllegalStateException("synthetic-secret");
		}

		@GetMapping("/relay")
		void relay() {
			client.build().get().uri("http://internal/probe").retrieve().toBodilessEntity();
		}
	}

	@Test
	void propagatesToInternalCall() throws Exception {
		String id = UUID.randomUUID().toString();
		var server = MockRestServiceServer.bindTo(client).build();
		server.expect(header(RequestDiagnostics.HEADER, id)).andRespond(withSuccess());
		mvc.perform(get("/relay").header(RequestDiagnostics.HEADER, id)).andExpect(status().isOk());
		server.verify();
	}

	@Test
	void malformedInputAndUnknownFailuresStayPrivate() throws Exception {
		String id = UUID.randomUUID().toString();
		mvc.perform(post("/number").header(RequestDiagnostics.HEADER, id)
						.contentType(MediaType.APPLICATION_JSON).content("synthetic-secret"))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("API_BAD_REQUEST"))
				.andExpect(jsonPath("$.correlationId").value(id))
				.andExpect(content().string(not(containsString("synthetic-secret"))));

		var result = mvc.perform(get("/fail").header(RequestDiagnostics.HEADER, "synthetic-secret"))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.status").value(500))
				.andExpect(content().string(not(containsString("synthetic-secret"))))
				.andReturn().getResponse();
		var generated = UUID.fromString(result.getHeader(RequestDiagnostics.HEADER));
		assertThat(result.getContentAsString()).contains(generated.toString());
	}
}
