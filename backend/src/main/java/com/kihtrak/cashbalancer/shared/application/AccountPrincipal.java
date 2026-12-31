package com.kihtrak.cashbalancer.shared.application;

import com.kihtrak.cashbalancer.shared.application.exception.RegistrationRequiredException;
import com.kihtrak.cashbalancer.shared.domain.ExternalIdentity;

import java.util.Optional;
import java.util.UUID;

/**
 * Identity established by the API security filter.
 *
 * @param identity verified provider identity
 * @param userId internal account ID, absent until registration
 * @param verifiedPhone phone number confirmed by the provider, if any
 */
public record AccountPrincipal(ExternalIdentity identity, Optional<UUID> userId, Optional<String> verifiedPhone) {

	/**
	 * Resolves the account for operations that require registration.
	 *
	 * @return the registered account ID
	 * @throws RegistrationRequiredException if the identity has no account
	 */
	public UUID requireUserId() {
		return userId.orElseThrow(RegistrationRequiredException::new);
	}
}
