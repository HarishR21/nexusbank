package tech.harishr.nexusbank.core.identity;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.anyString;

class StaffRecoveryTests {
	@Test
	void approvedRecoveryEndsSessionsAndReplacesOnlySecondFactors() throws Exception {
		var calls = new CopyOnWriteArrayList<String>();
		var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/admin/realms/employees/users/staff/", exchange -> {
			try (exchange) {
				String path = exchange.getRequestURI().toString().substring("/admin/realms/employees/users/staff/".length());
				String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
				calls.add(exchange.getRequestMethod() + " " + path + body);
				if (path.equals("credentials")) {
					byte[] data = """
							[{"id":"keep","type":"password"},{"id":"lost","type":"otp"}]
							""".getBytes(StandardCharsets.UTF_8);
					exchange.getResponseHeaders().set("Content-Type", "application/json");
					exchange.sendResponseHeaders(200, data.length);
					exchange.getResponseBody().write(data);
				} else {
					exchange.sendResponseHeaders(204, -1);
				}
			}
		});
		server.start();
		try {
			var db = mock(JdbcClient.class);
			when(db.sql(anyString())).thenReturn(mock(JdbcClient.StatementSpec.class, RETURNS_SELF));
			var issuer = "http://127.0.0.1:" + server.getAddress().getPort() + "/realms/employees";
			new StaffInvitations(db, issuer, "synthetic").recover(UUID.randomUUID(), "staff", UUID.randomUUID());
			assertThat(List.copyOf(calls)).containsExactly("POST logout", "GET credentials",
					"DELETE credentials/lost", "PUT execute-actions-email?lifespan=86400[\"CONFIGURE_TOTP\"]");
		} finally {
			server.stop(0);
		}
	}
}
