package com.kihtrak.cashbalancer.infrastructure.firebase.auth;

import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

@Component
public class FirebaseIdentityExtractor {

	/**
	 * Extracts the Firebase issuer and UID that identify the same user across token refreshes.
	 *
	 * @param jwt Firebase ID token verified by Firebase Admin
	 * @return the stable external identity
	 * @throws InvalidBearerTokenException if the issuer or subject is missing or blank
	 */
	public ExternalIdentity extract(Jwt jwt) {
		String issuer = jwt.getClaimAsString(JwtClaimNames.ISS);
		String subject = jwt.getSubject();
		if (issuer == null || issuer.isBlank() || subject == null || subject.isBlank()) {
			throw new InvalidBearerTokenException("Missing issuer or subject");
		}
		return new ExternalIdentity(issuer, subject);
	}
}
