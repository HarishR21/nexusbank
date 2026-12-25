package tech.harishr.nexusbank.customer.identity;

import java.util.List;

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
class IdentityEndpoint {
	private final JdbcClient jdbc;

	IdentityEndpoint(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Bean
	SecurityFilterChain identitySecurity(HttpSecurity http) {
		return http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(a -> a.requestMatchers("/actuator/health").permitAll()
						.requestMatchers("/internal/v1/identity").authenticated().anyRequest().denyAll())
				.oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults())).build();
	}

	record Access(String identityCategory, String digitalBankingStatus, List<String> permittedActions, String nextScreen) {
	}

	@GetMapping("/internal/v1/identity")
	Access resolve(@AuthenticationPrincipal Jwt token) {
		if (!Boolean.TRUE.equals(token.getClaim("email_verified")) || !"customer-portal".equals(token.getClaim("azp"))) {
			throw denied();
		}
		return jdbc.sql("""
				SELECT i.customer_id, i.digital_banking_status, c.status
				FROM customer.customer_identities i
				LEFT JOIN customer.customers c ON c.id = i.customer_id
				WHERE i.identity_issuer = ? AND i.identity_subject = ?
				""").params(token.getIssuer().toString(), token.getSubject())
				.query((row, index) -> {
					var access = row.getString("digital_banking_status");
					if (row.getObject("customer_id") == null) {
						return new Access("APPLICANT", access, List.of("VIEW_OWN_APPLICATION"), "APPLICATION_STATUS");
					}
					if (!"ACTIVE".equals(access)) {
						throw denied();
					}
					return switch (row.getString("status")) {
						case "ACTIVE" -> new Access("CUSTOMER", access, List.of("VIEW_BANKING_DASHBOARD"), "BANKING");
						case "RESTRICTED" -> new Access("CUSTOMER", access, List.of(), "RESTRICTED");
						default -> throw denied();
					};
				}).optional().orElseThrow(IdentityEndpoint::denied);
	}

	private static ResponseStatusException denied() {
		return new ResponseStatusException(HttpStatus.FORBIDDEN);
	}
}
