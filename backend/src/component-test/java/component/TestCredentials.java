package component;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

@TestConfiguration(proxyBeanMethods = false)
class TestCredentials {

	@Bean
	JwtDecoder testTokens() {
		return token -> {
			var jwt = Jwt.withTokenValue(token).header("alg", "RS256")
					.issuer("https://securetoken.google.com/cash-balancer-test");
			return switch (token) {
				case "first", "refreshed" -> jwt.subject("provider-user-a").build();
				case "second" -> jwt.subject("provider-user-b").build();
				case "verified" -> jwt.subject("provider-user-a").claim("phone_number", "+12025550123").build();
				default -> throw new BadJwtException("Unknown test credential");
			};
		};
	}
}
