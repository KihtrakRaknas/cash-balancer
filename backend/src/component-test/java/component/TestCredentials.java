package component;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.core.DefaultOAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.server.resource.introspection.BadOpaqueTokenException;
import org.springframework.security.oauth2.server.resource.introspection.OpaqueTokenIntrospector;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@TestConfiguration(proxyBeanMethods = false)
class TestCredentials {

	@Bean
	OpaqueTokenIntrospector registrationTokens() {
		var first = UUID.randomUUID().toString();
		var second = UUID.randomUUID().toString();
		return token -> switch (token) {
			case "first" -> new DefaultOAuth2AuthenticatedPrincipal(Map.of("sub", first), List.of());
			case "second" -> new DefaultOAuth2AuthenticatedPrincipal(Map.of("sub", second), List.of());
			case "verified" -> new DefaultOAuth2AuthenticatedPrincipal(Map.of("sub", first,
					"phone_number", "+12025550123", "phone_number_verified", true), List.of());
			default -> throw new BadOpaqueTokenException("Unknown test credential");
		};
	}
}
