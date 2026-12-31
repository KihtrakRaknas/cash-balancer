package com.kihtrak.cashbalancer.users.application;

import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.shared.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class RegistrationService {

	private final UserRepository users;

	public RegistrationService(UserRepository users) {
		this.users = users;
	}

	/**
	 * Creates a profile and reserves its identifiers in one write.
	 *
	 * @param identity verified external identity to link to the new account
	 * @param verifiedPhone phone number verified by the identity provider, if any
	 * @param name display name
	 * @param username requested username
	 * @return the newly registered profile
	 * @throws DuplicateRecordException if an identifier is already registered
	 * @throws ReadFailureException if checking account identifiers fails
	 * @throws WriteFailureException if the profile cannot be saved
	 */
	public UserProfile register(ExternalIdentity identity, Optional<String> verifiedPhone, String name, String username) {
		var profile = new UserProfile(UUID.randomUUID(), name, username, verifiedPhone, Optional.empty());
		users.createUser(identity, profile);
		return profile;
	}
}
