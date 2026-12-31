package com.kihtrak.cashbalancer.auth.adapter.out.firebase;

import com.kihtrak.cashbalancer.shared.domain.ExternalIdentity;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class FirebaseIdentityExtractorTests {

	private static final String ISSUER = "https://issuer.example";
	private static final String PROVIDER_UID = "provider-uid";
	private static final ExternalIdentity EXPECTED_IDENTITY = new ExternalIdentity(ISSUER, PROVIDER_UID);
	private static final Jwt VALID_TOKEN = tokenBuilder().issuer(ISSUER).subject(PROVIDER_UID).build();
	private static final Jwt TOKEN_WITHOUT_SUBJECT = tokenBuilder().issuer(ISSUER).build();
	private static final Jwt TOKEN_WITHOUT_ISSUER = tokenBuilder().subject(PROVIDER_UID).build();

	@InjectMocks
	private FirebaseIdentityExtractor extractor;

	private static Jwt.Builder tokenBuilder() {
		return Jwt.withTokenValue("test").header("alg", "RS256");
	}

	@Nested
	class Extract {

		/** Verifies that the external identity preserves the issuer and provider UID. */
		@Test
		void keepsTheIssuerAndProviderUid() {
			assertThat(extractor.extract(VALID_TOKEN)).isEqualTo(EXPECTED_IDENTITY);
		}

		/** Verifies that a token without a subject is rejected. */
		@Test
		void rejectsMissingSubject() {
			assertThatThrownBy(() -> extractor.extract(TOKEN_WITHOUT_SUBJECT))
					.isInstanceOf(InvalidBearerTokenException.class);
		}

		/** Verifies that a token without an issuer is rejected. */
		@Test
		void rejectsMissingIssuer() {
			assertThatThrownBy(() -> extractor.extract(TOKEN_WITHOUT_ISSUER))
					.isInstanceOf(InvalidBearerTokenException.class);
		}
	}
}
