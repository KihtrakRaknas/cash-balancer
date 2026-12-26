package com.kihtrak.cashbalancer.auth.adapter.out.firebase;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseToken;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FirebaseAuthenticationConfigurationTests {

	private final FirebaseAuth auth = mock(FirebaseAuth.class);

	@Nested
	class Decoder {

		@Test
		void passesVerifiedFirebaseClaimsToSpringSecurity() throws FirebaseAuthException {
			var verified = mock(FirebaseToken.class);
			when(auth.verifyIdToken("valid")).thenReturn(verified);
			when(verified.getClaims()).thenReturn(Map.of(
					"iss", "https://securetoken.google.com/example", "sub", "firebase-uid",
					"aud", "example", "iat", 1700000000L, "exp", 1700003600L, "phone_number", "+12025550123"));

			var jwt = FirebaseAuthenticationConfiguration.decoder(auth).decode("valid");

			assertThat(jwt.getSubject()).isEqualTo("firebase-uid");
			assertThat(jwt.getIssuer().toString()).isEqualTo("https://securetoken.google.com/example");
			assertThat(jwt.getClaimAsString("phone_number")).isEqualTo("+12025550123");
		}

		@Test
		void rejectsTokensThatFailFirebaseVerification() throws FirebaseAuthException {
			when(auth.verifyIdToken("invalid")).thenThrow(mock(FirebaseAuthException.class));

			assertThatThrownBy(() -> FirebaseAuthenticationConfiguration.decoder(auth).decode("invalid"))
					.isInstanceOf(BadJwtException.class);
		}
	}
}
