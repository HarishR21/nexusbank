package tech.harishr.nexusbank.core.identity;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
@Profile("!staff-admin")
class StaffSecurity {
	@Bean
	@Profile("!employee & !identity")
	SecurityFilterChain baseline(HttpSecurity http) {
		return http.authorizeHttpRequests(a -> a.requestMatchers("/internal/**").denyAll()
				.anyRequest().permitAll()).build();
	}

	@Bean
	@Order(1)
	@Profile("identity & employee")
	SecurityFilterChain customerPayments(HttpSecurity http, @Value("${CUSTOMER_ISSUER}") String issuer,
			@Value("${CUSTOMER_JWKS}") String keys) {
		// Employee tokens must never authorize a customer payment, even with the same audience.
		var decoder = NimbusJwtDecoder.withJwkSetUri(keys).build();
		decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer),
				new JwtClaimValidator<java.util.List<String>>("aud", aud -> aud != null && aud.contains("core-banking-service"))));
		return http.securityMatcher("/internal/v1/transaction-challenges", "/internal/v1/transaction-challenges/**")
				.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.csrf(c -> c.disable()).authorizeHttpRequests(a -> a.anyRequest().authenticated())
				.oauth2ResourceServer(o -> o.jwt(j -> j.decoder(decoder))).build();
	}

	@Bean
	@Profile("identity & !employee")
	SecurityFilterChain payments(HttpSecurity http) {
		return http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.csrf(c -> c.ignoringRequestMatchers("/internal/v1/transaction-challenges/**"))
				.authorizeHttpRequests(a -> a.requestMatchers("/actuator/health").permitAll()
						.requestMatchers("/internal/v1/transaction-challenges", "/internal/v1/transaction-challenges/**")
						.authenticated().anyRequest().denyAll())
				.oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults())).build();
	}

	@Bean
	@Profile("employee")
	SecurityFilterChain employee(HttpSecurity http) {
		return http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.csrf(c -> c.ignoringRequestMatchers("/internal/**"))
				.authorizeHttpRequests(a -> a.requestMatchers("/actuator/health").permitAll()
						.requestMatchers("/internal/v1/staff/**", "/internal/v1/branches", "/internal/v1/branches/**", "/internal/v1/identity", "/internal/v1/identity/**", "/internal/v1/staff-recoveries/*/approve")
						.authenticated().anyRequest().denyAll())
				.oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults())).build();
	}
}
