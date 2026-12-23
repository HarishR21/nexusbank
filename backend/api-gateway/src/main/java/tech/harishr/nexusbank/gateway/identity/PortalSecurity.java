package tech.harishr.nexusbank.gateway.identity;

import java.net.URI;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.client.web.server.WebSessionServerOAuth2AuthorizedClientRepository;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.authentication.RedirectServerAuthenticationSuccessHandler;
import org.springframework.security.web.server.authentication.logout.WebSessionServerLogoutHandler;
import org.springframework.security.web.server.csrf.CookieServerCsrfTokenRepository;
import org.springframework.security.web.server.csrf.ServerCsrfTokenRequestAttributeHandler;
import org.springframework.security.web.server.util.matcher.ServerWebExchangeMatchers;
import org.springframework.session.data.redis.config.annotation.web.server.EnableRedisWebSession;
import org.springframework.web.server.session.CookieWebSessionIdResolver;
import org.springframework.web.server.ResponseStatusException;

@Configuration(proxyBeanMethods = false)
class PortalSecurity {
	@Bean
	@Profile("!identity & !employee")
	SecurityWebFilterChain baseline(ServerHttpSecurity http) {
		return http.securityMatcher(ServerWebExchangeMatchers.pathMatchers("/api/**", "/auth/**", "/internal/**"))
				.authorizeExchange(a -> a.anyExchange().denyAll()).build();
	}

	@Configuration(proxyBeanMethods = false)
	@Profile("identity & !employee")
	@EnableRedisWebSession(maxInactiveIntervalInSeconds = 900, redisNamespace = "nexus:customer")
	static class CustomerSecurity {}

	@Configuration(proxyBeanMethods = false)
	@Profile("employee & !identity")
	@EnableRedisWebSession(maxInactiveIntervalInSeconds = 900, redisNamespace = "nexus:employee")
	static class EmployeeSecurity {}

	@Configuration(proxyBeanMethods = false)
	@Profile({"identity & !employee", "employee & !identity"})
	static class SharedSecurity {
		@Value("${portal.registration:customer}")
		String registration;

		@Bean
		LettuceConnectionFactory connectionFactory(@Value("${REDIS_HOST:127.0.0.1}") String host,
				@Value("${REDIS_PORT:6379}") int port) {
			return new LettuceConnectionFactory(host, port);
		}

		@Bean
		CookieWebSessionIdResolver webSessionIdResolver(@Value("${portal.origin:${CUSTOMER_ORIGIN:}}") String origin) {
			var resolver = new CookieWebSessionIdResolver();
			resolver.setCookieName("employee".equals(registration) ? "NB_EMPLOYEE" : "NB_CUSTOMER");
			boolean secure = !"127.0.0.1".equals(URI.create(origin).getHost());
			resolver.addCookieInitializer(c -> c.httpOnly(true).secure(secure).sameSite("Lax").path("/"));
			return resolver;
		}

		@Bean
		WebSessionServerOAuth2AuthorizedClientRepository clients() {
			return new WebSessionServerOAuth2AuthorizedClientRepository();
		}

		@Bean
		SecurityWebFilterChain portal(ServerHttpSecurity http, WebSessionServerOAuth2AuthorizedClientRepository clients,
				SessionPortal sessions) {
			return http.authorizeExchange(a -> a
					.pathMatchers("/", "/access", "/*.js", "/*.css", "/favicon.ico", "/actuator/health",
							"/auth/login", "/auth/callback", "/oauth2/authorization/" + registration).permitAll()
					.pathMatchers("customer".equals(registration) ? "/api/v1/transaction-challenges/**" : "/api/v1/me")
					.authenticated()
					.pathMatchers("employee".equals(registration) ? "/api/v1/branches/**" : "/api/v1/me").authenticated()
					.pathMatchers("employee".equals(registration) ? "/api/v1/staff/**" : "/api/v1/me").authenticated()
					.pathMatchers("/api/v1/me", "/api/v1/me/sessions", "/api/v1/me/sessions/*",
							"/api/v1/me/login-history", "employee".equals(registration)
							? "/api/v1/staff-recoveries/*/approve" : "/api/v1/banking-dashboard")
					.authenticated().anyExchange().denyAll())
					.exceptionHandling(e -> e.authenticationEntryPoint((exchange, failure) -> {
						exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
						return exchange.getResponse().setComplete();
					}))
					.requestCache(ServerHttpSecurity.RequestCacheSpec::disable)
					.csrf(c -> c.csrfTokenRepository(CookieServerCsrfTokenRepository.withHttpOnlyFalse())
							.csrfTokenRequestHandler(new ServerCsrfTokenRequestAttributeHandler()))
					.oauth2Login(o -> o.authorizedClientRepository(clients)
							.authenticationMatcher(ServerWebExchangeMatchers.pathMatchers("/auth/callback"))
							.authenticationSuccessHandler(new RedirectServerAuthenticationSuccessHandler("/access")))
					.logout(l -> l.logoutUrl("/auth/logout").logoutHandler((exchange, authentication) ->
							sessions.logout(authentication, exchange.getExchange())
									.onErrorResume(ResponseStatusException.class, error ->
											error.getStatusCode().value() == 401 ? reactor.core.publisher.Mono.empty()
													: reactor.core.publisher.Mono.error(error))
									.then(new WebSessionServerLogoutHandler().logout(exchange, authentication)))
							.logoutSuccessHandler((exchange, authentication) -> {
								exchange.getExchange().getResponse().setStatusCode(HttpStatus.NO_CONTENT);
								return exchange.getExchange().getResponse().setComplete();
							})).build();
		}
	}
}
