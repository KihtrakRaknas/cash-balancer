package com.kihtrak.cashbalancer.config;

import com.kihtrak.cashbalancer.infrastructure.auth.IdentityResolver;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfException;

import java.io.IOException;
import java.util.List;

@Configuration(proxyBeanMethods = false)
class SecurityConfiguration {

	private static final SimpleGrantedAuthority REGISTERED = new SimpleGrantedAuthority("REGISTERED");

	@Bean
	@Order(1)
	SecurityFilterChain apiSecurity(HttpSecurity http, IdentityResolver identities,
			ObjectProvider<JwtDecoder> decoders) {
		var decoder = decoders.getIfAvailable(() -> token -> {
			throw new BadJwtException("No trusted JWT issuer configured");
		});
		AuthenticationEntryPoint unauthorized = (request, response, exception) -> writeUnauthorized(response);

		return http.securityMatcher("/api/v1/**")
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.exceptionHandling(errors -> errors.authenticationEntryPoint(unauthorized)
						.accessDeniedHandler((request, response, denied) -> {
							// Spring exempts bearer requests. Other writes can fail CSRF before authentication.
							if (denied instanceof CsrfException) {
								writeUnauthorized(response);
								return;
							}
							response.setStatus(403);
							response.setContentType("application/json");
							response.getWriter().write("""
									{"code":"FORBIDDEN","message":"Access denied"}
									""");
						}))
				.authorizeHttpRequests(auth -> auth
						.requestMatchers(HttpMethod.GET, "/api/v1/users/username-availability").permitAll()
						.requestMatchers(HttpMethod.POST, "/api/v1/users").authenticated()
						.requestMatchers(HttpMethod.GET, "/api/v1/users/me").authenticated()
						.requestMatchers(HttpMethod.PUT, "/api/v1/users/me/image").authenticated()
						.requestMatchers(HttpMethod.DELETE, "/api/v1/users/me/image").authenticated()
						.requestMatchers(HttpMethod.PATCH, "/api/v1/users/me").authenticated()
						.anyRequest().hasAuthority(REGISTERED.getAuthority()))
				.oauth2ResourceServer(oauth -> oauth.authenticationEntryPoint(unauthorized)
						.jwt(jwt -> jwt.decoder(decoder).jwtAuthenticationConverter(token -> {
							var principal = identities.resolve(token);
							return new JwtAuthenticationToken(token, principal,
									principal.userId().isPresent() ? List.of(REGISTERED) : List.of());
						})))
				.build();
	}

	private static void writeUnauthorized(HttpServletResponse response) throws IOException {
		response.setStatus(401);
		response.setHeader("WWW-Authenticate", "Bearer");
		response.setContentType("application/json");
		response.getWriter().write("""
				{"code":"UNAUTHENTICATED","message":"A valid bearer token is required"}
				""");
	}

	@Bean
	SecurityFilterChain nonApiSecurity(HttpSecurity http) {
		return http.authorizeHttpRequests(auth -> auth
						.requestMatchers("/actuator/health").permitAll()
						.anyRequest().denyAll())
				.build();
	}
}
