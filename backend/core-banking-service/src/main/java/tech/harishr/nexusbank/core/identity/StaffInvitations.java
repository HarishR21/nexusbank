package tech.harishr.nexusbank.core.identity;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

@Service
@Profile({"staff-admin", "employee"})
public class StaffInvitations {
	private final JdbcClient db;
	private final RestClient admin;
	private final String issuer;

	StaffInvitations(JdbcClient db, String issuer, String token) {
		this(db, issuer, token, issuer, "");
	}

	@org.springframework.beans.factory.annotation.Autowired
	StaffInvitations(JdbcClient db, @Value("${EMPLOYEE_ISSUER}") String issuer,
			@Value("${STAFF_ADMIN_TOKEN:}") String token, @Value("${STAFF_INTERNAL_ISSUER:${EMPLOYEE_ISSUER}}") String internal,
			@Value("${STAFF_CLIENT_SECRET:}") String secret) {
		this.db = db;
		this.issuer = issuer;
		if (!issuer.endsWith("/realms/employees")) {
			throw new IllegalArgumentException("Expected staff realm");
		}
		this.admin = RestClient.builder().baseUrl(internal.replace("/realms/employees", "/admin/realms/employees"))
				.defaultRequest(r -> r.headers(h -> h.setBearerAuth(secret.isBlank() ? token : serviceToken(internal, secret))))
				.build();
	}

	record Token(String access_token) {}

	private String serviceToken(String internal, String secret) {
		var form = new org.springframework.util.LinkedMultiValueMap<String,String>();
		form.add("grant_type", "client_credentials");
		form.add("client_id", "staff-provisioner");
		form.add("client_secret", secret);
		return RestClient.create().post().uri(internal + "/protocol/openid-connect/token")
				.body(form).retrieve().body(Token.class).access_token();
	}

	record Remote(UUID id, String username, String email, boolean enabled, boolean emailVerified,
			List<String> requiredActions) {}

	private String provision(String number, String email, boolean reconcile) {
		var actions = List.of("VERIFY_EMAIL", "UPDATE_PASSWORD", "CONFIGURE_TOTP");
		if (reconcile) {
			var existing = admin.get().uri("/users?username={name}&exact=true&briefRepresentation=false", number)
					.retrieve().body(Remote[].class);
			if (existing.length > 0) {
				var user = existing[0];
				if (existing.length != 1 || !number.equalsIgnoreCase(user.username()) || !email.equals(user.email())
						|| !user.enabled() || user.emailVerified() || !user.requiredActions().containsAll(actions)) {
					throw new IllegalStateException("Staff account requires operator reconciliation");
				}
				return user.id().toString();
			}
		}
		var location = admin.post().uri("/users").body(Map.of("username", number, "email", email, "enabled", true,
				"emailVerified", false, "requiredActions", actions)).retrieve().toBodilessEntity().getHeaders().getLocation();
		return UUID.fromString(location.getPath().substring(location.getPath().lastIndexOf('/') + 1)).toString();
	}

	@Transactional
	public void invite(UUID employee, UUID approval, UUID request) {
		var staff = db.sql("""
				SELECT employee_number, email FROM organization.employees
				WHERE id=? AND approval_id=? AND employed FOR UPDATE
				""").params(employee, approval).query().singleRow();
		if (db.sql("SELECT id FROM organization.employee_invitations WHERE id=?")
				.param(request).query(UUID.class).optional().isPresent()) {
			return;
		}
		var pending = db.sql("""
				SELECT id, identity_subject, activation_status, identity_issuer FROM organization.employee_identities
				WHERE employee_id=? FOR UPDATE
				""").param(employee).query().listOfRows().stream().findFirst();
		UUID identity = UUID.randomUUID();
		if (pending.isPresent()) {
			var row = pending.get();
			if (!"INVITATION_PENDING".equals(row.get("activation_status")) ||
					!issuer.equals(row.get("identity_issuer"))) {
				throw new IllegalStateException("Not pending");
			}
			identity = (UUID) row.get("id");
			int changed = db.sql("""
					UPDATE organization.employee_invitations SET status=CASE WHEN expires_at<=now()
					THEN 'EXPIRED' ELSE 'SUPERSEDED' END, updated_at=now(), version=version+1
					WHERE identity_id=? AND purpose='ACTIVATION' AND status='PENDING'
					""").param(identity).update();
			if (changed != 1) {
				throw new IllegalStateException("No pending activation");
			}
			// A superseded action link must never configure the replacement subject.
			admin.delete().uri("/users/{id}", row.get("identity_subject")).retrieve().toBodilessEntity();
		}
		String subject = provision((String) staff.get("employee_number"), (String) staff.get("email"), approval.equals(request));
		db.sql("""
				INSERT INTO organization.employee_identities(id, employee_id, identity_issuer, identity_subject, activation_status)
				VALUES (?,?,?,?,'INVITATION_PENDING') ON CONFLICT (employee_id) DO UPDATE
				SET identity_subject=excluded.identity_subject, updated_at=now(), version=employee_identities.version+1
				""").params(identity, employee, issuer, subject).update();
		send(identity, subject, request, "ACTIVATION", List.of("VERIFY_EMAIL", "UPDATE_PASSWORD", "CONFIGURE_TOTP"));
	}

	record Credential(String id, String type) {}

	void recover(UUID identity, String subject, UUID request) {
		admin.post().uri("/users/{id}/logout", subject).retrieve().toBodilessEntity();
		var credentials = admin.get().uri("/users/{id}/credentials", subject)
				.retrieve().body(Credential[].class);
		for (var credential : credentials) {
			if ("otp".equals(credential.type()) || "recovery-authn-codes".equals(credential.type())) {
				admin.delete().uri("/users/{id}/credentials/{credential}", subject, credential.id())
						.retrieve().toBodilessEntity();
			}
		}
		send(identity, subject, request, "RECOVERY", List.of("CONFIGURE_TOTP"));
	}

	private void send(UUID identity, String subject, UUID request, String purpose, List<String> actions) {
		db.sql("""
				INSERT INTO organization.employee_invitations(id,identity_id,purpose,status,provider_reference)
				VALUES (?,?,?,'PENDING',?)
				""").params(request, identity, purpose, subject).update();
		admin.put().uri("/users/{id}/execute-actions-email?lifespan=86400", subject)
				.body(actions).retrieve().toBodilessEntity();
	}
}
