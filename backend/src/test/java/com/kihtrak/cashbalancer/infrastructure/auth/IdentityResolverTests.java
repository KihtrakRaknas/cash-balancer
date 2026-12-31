package com.kihtrak.cashbalancer.infrastructure.auth;

import com.kihtrak.cashbalancer.auth.adapter.out.firebase.FirebaseIdentityExtractor;
import com.kihtrak.cashbalancer.shared.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IdentityResolverTests {

	private final UserRepository users = mock(UserRepository.class);
	private final IdentityResolver resolver = new IdentityResolver(new FirebaseIdentityExtractor(), users);
	private final ExternalIdentity identity = new ExternalIdentity("https://issuer.example", "uid");
	private final Jwt token = Jwt.withTokenValue("test").header("alg", "RS256")
			.issuer(identity.issuer()).subject(identity.subject()).claim("phone_number", "+12025550123").build();

	@Nested
	class Resolve {

		@Test
		void resolvesTheInternalAccountId() {
			var id = UUID.randomUUID();
			when(users.findByIdentity(identity)).thenReturn(Optional.of(id));

			assertThat(resolver.resolve(token).userId()).contains(id);
		}

		@Test
		void keepsTheVerifiedPhoneBeforeRegistration() {
			when(users.findByIdentity(identity)).thenReturn(Optional.empty());

			var principal = resolver.resolve(token);
			assertThat(principal.userId()).isEmpty();
			assertThat(principal.verifiedPhone()).contains("+12025550123");
		}
	}
}
