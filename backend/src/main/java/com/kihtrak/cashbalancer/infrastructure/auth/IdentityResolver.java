package com.kihtrak.cashbalancer.infrastructure.auth;

import com.kihtrak.cashbalancer.infrastructure.firebase.auth.FirebaseIdentityExtractor;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.users.application.AccountPrincipal;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository;
import org.springframework.security.oauth2.core.oidc.StandardClaimNames;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Maps a verified identity provider token to a Cash Balancer principal. */
@Component
public class IdentityResolver {

	private final FirebaseIdentityExtractor extractor;
	private final UserRepository users;

	IdentityResolver(FirebaseIdentityExtractor extractor, UserRepository users) {
		this.extractor = extractor;
		this.users = users;
	}

	/**
	 * Resolves the external identity and its account, if registered.
	 *
	 * @param jwt token already verified by the configured decoder
	 * @return the caller's principal, with an empty user ID before registration
	 * @throws InvalidBearerTokenException if required identity claims are missing or invalid
	 * @throws ReadFailureException if the account lookup fails
	 */
	public AccountPrincipal resolve(Jwt jwt) {
		var identity = extractor.extract(jwt);
		var account = users.findByIdentity(identity);
		var phone = Optional.ofNullable(jwt.getClaimAsString(StandardClaimNames.PHONE_NUMBER));
		return new AccountPrincipal(identity, account, phone);
	}
}
