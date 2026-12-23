package tech.harishr.nexusbank.core.identity;

import org.springframework.context.annotation.Bean;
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
						.requestMatchers("/internal/v1/identity", "/internal/v1/identity/**", "/internal/v1/staff-recoveries/*/approve")
						.authenticated().anyRequest().denyAll())
				.oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults())).build();
	}
}
