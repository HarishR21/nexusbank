package tech.harishr.nexusbank.core.staffing;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Instant;
import java.util.UUID;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import tech.harishr.nexusbank.core.identity.StaffAccess;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
		"EMPLOYEE_ISSUER=https://example.invalid/realms/employees",
		"CUSTOMER_ISSUER=https://example.invalid/realms/customers",
		"CUSTOMER_JWKS=http://127.0.0.1:1/customer-keys",
		"CUSTOMER_SERVICE_URL=http://127.0.0.1:1",
		"spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://127.0.0.1:1/keys"
})
@ActiveProfiles({"test","identity","employee"})
@Transactional
class EmployeeSessionTests {
	private static HttpServer provider;
	@Autowired
	private JdbcClient db;
	@Autowired
	private StaffAccess staff;
	@Autowired
	private StaffDirectory directory;

	@DynamicPropertySource
	static void userInfo(DynamicPropertyRegistry properties) throws IOException {
		provider = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
		provider.createContext("/realms/employees/protocol/openid-connect/userinfo", exchange -> {
			exchange.sendResponseHeaders(200,-1);
			exchange.close();
		});
		provider.start();
		properties.add("PORTAL_INTERNAL_ISSUER", () -> "http://127.0.0.1:" + provider.getAddress().getPort()
				+ "/realms/employees");
	}

	@AfterAll
	static void stop() {
		if (provider != null) {
			provider.stop(0);
		}
	}

	private Jwt login(UUID id, long started) {
		return Jwt.withTokenValue("synthetic").header("alg","none").issuer("https://example.invalid/realms/employees")
				.subject(id.toString()).claim("sid",UUID.randomUUID().toString()).claim("azp","employee-portal")
				.claim("staff_mfa","totp").claim("email_verified",true).claim("staff_started",Long.toString(started)).build();
	}

	@Test
	void consumeOnceReplacePriorSessionAndDenySuspendedStaff() {
		var employee = UUID.randomUUID();
		var manager = UUID.randomUUID();
		for (var id : new UUID[]{employee,manager}) {
			db.sql("INSERT INTO organization.employees(id,email,role_code,approval_id) VALUES (?,?,?,?)")
					.params(id,id+"@example.invalid",id.equals(manager) ? "OM" : "AUDITOR",UUID.randomUUID()).update();
		}
		db.sql("""
				INSERT INTO organization.employee_identities(id,employee_id,identity_issuer,identity_subject,activation_status,valid_after)
				VALUES (?,?,'https://example.invalid/realms/employees',?,'INVITATION_PENDING',now()-interval '1 hour')
				""").params(employee,employee,employee.toString()).update();
		db.sql("""
				INSERT INTO organization.employee_invitations(id,identity_id,purpose,status,provider_reference)
				VALUES (?,?,'ACTIVATION','PENDING',?)
				""").params(UUID.randomUUID(),employee,employee.toString()).update();
		long now = Instant.now().toEpochMilli();
		var first = login(employee,now-2000);
		var second = login(employee,now-1000);
		assertThat(staff.resolve(first).role()).isEqualTo("AUDITOR");
		assertThat(db.sql("SELECT status FROM organization.employee_invitations WHERE identity_id=?")
				.param(employee).query(String.class).single()).isEqualTo("CONSUMED");
		staff.resolve(second);
		assertThat(db.sql("SELECT end_reason FROM organization.portal_sessions WHERE provider_session=?")
				.param(first.getClaimAsString("sid")).query(String.class).single()).isEqualTo("REPLACED");
		directory.transition(manager,employee,new StaffDirectory.Change(0L,"SUSPENDED","Access review"));
		assertThat(db.sql("SELECT count(*) FROM organization.portal_sessions WHERE subject=? AND ended_at IS NULL")
				.param(employee.toString()).query(Long.class).single()).isZero();
		assertThatThrownBy(() -> staff.resolve(second)).isInstanceOf(ResponseStatusException.class);
	}
}
