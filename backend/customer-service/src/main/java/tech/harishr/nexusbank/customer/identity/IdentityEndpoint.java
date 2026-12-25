package tech.harishr.nexusbank.customer.identity;

import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import tech.harishr.nexusbank.common.security.PortalSessions;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Profile("identity")
class IdentityEndpoint extends PortalSessions {
	private final JdbcClient jdbc;

	IdentityEndpoint(JdbcClient jdbc) {
		super(jdbc, false);
		this.jdbc = jdbc;
	}

	@Bean
	SecurityFilterChain identitySecurity(HttpSecurity http) {
		return http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.csrf(c -> c.ignoringRequestMatchers("/internal/v1/identity/**"))
				.authorizeHttpRequests(a -> a.requestMatchers("/actuator/health").permitAll()
						.requestMatchers("/internal/v1/identity", "/internal/v1/identity/**").authenticated().anyRequest().denyAll())
				.oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults())).build();
	}

	record Access(String identityCategory, String digitalBankingStatus, List<String> permittedActions, String nextScreen) {
	}

	@GetMapping("/internal/v1/identity")
	@Transactional
	public Access resolve(@AuthenticationPrincipal Jwt token) {
		if (!Boolean.TRUE.equals(token.getClaim("email_verified")) || !"customer-portal".equals(token.getClaim("azp"))) {
			throw denied();
		}
		var result = jdbc.sql("""
				SELECT i.customer_id, i.digital_banking_status, c.status
				FROM customer.customer_identities i
				LEFT JOIN customer.customers c ON c.id = i.customer_id
				WHERE i.identity_issuer = ? AND i.identity_subject = ?
				FOR SHARE OF i
				""").params(token.getIssuer().toString(), token.getSubject())
				.query((row, index) -> {
					var access = row.getString("digital_banking_status");
					if ("SUSPENDED".equals(access) || "DEACTIVATED".equals(access)) {
						throw denied();
					}
					if (row.getObject("customer_id") == null) {
						return new Access("APPLICANT", access, List.of("VIEW_OWN_APPLICATION"), "APPLICATION_STATUS");
					}
					if (!"ACTIVE".equals(access)) {
						throw denied();
					}
					return switch (row.getString("status")) {
						case "ACTIVE" -> new Access("CUSTOMER", access,
								List.of("VIEW_BANKING_DASHBOARD", "VERIFY_TRANSACTION"), "BANKING");
						case "RESTRICTED" -> new Access("CUSTOMER", access, List.of(), "RESTRICTED");
						default -> throw denied();
					};
				}).optional().orElseThrow(IdentityEndpoint::denied);
		admit(token);
		return result;
	}

	record PaymentOwner(java.util.UUID customerId, String email) {}

	@GetMapping("/internal/v1/identity/payment-owner")
	@Transactional
	public PaymentOwner paymentOwner(@AuthenticationPrincipal Jwt token) {
		var access = resolve(token);
		String email = token.getClaimAsString("email");
		if (!access.permittedActions().contains("VERIFY_TRANSACTION") || email == null || email.isBlank()) {
			throw denied();
		}
		var id = jdbc.sql("""
				SELECT i.customer_id FROM customer.customer_identities i
				JOIN customer.customers c ON c.id=i.customer_id
				WHERE i.identity_issuer=? AND i.identity_subject=? AND c.status='ACTIVE'
				AND i.digital_banking_status='ACTIVE' FOR SHARE OF i,c
				""").params(token.getIssuer().toString(), token.getSubject())
				.query(java.util.UUID.class).optional().orElseThrow(IdentityEndpoint::denied);
		return new PaymentOwner(id, email);
	}

	private static ResponseStatusException denied() {
		return new ResponseStatusException(HttpStatus.FORBIDDEN);
	}
}
