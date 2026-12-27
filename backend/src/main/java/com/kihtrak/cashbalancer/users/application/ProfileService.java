package com.kihtrak.cashbalancer.users.application;

import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.MissingAccountException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class ProfileService {

	private final UserRepository userRepository;

	public ProfileService(UserRepository userRepository) {
		this.userRepository = userRepository;
	}

	/**
	 * Looks up the signed-in user's profile.
	 *
	 * @param accountPrincipal authenticated identity and its account mapping
	 * @return the authenticated user's profile, or empty before registration or after deletion
	 * @throws ReadFailureException if the profile lookup fails
	 */
	public Optional<UserProfile> findProfile(AccountPrincipal accountPrincipal) {
		return accountPrincipal.userId().flatMap(userRepository::findById);
	}

	/**
	 * Updates one editable field and retrieves the authenticated user's saved profile.
	 *
	 * @param accountPrincipal authenticated account
	 * @param name new display name when editing the name
	 * @param username new username when editing the username
	 * @return the profile after the update
	 * @throws IllegalArgumentException if both or neither field is supplied
	 * @throws MissingAccountException if the authenticated user has no registered account
	 * @throws DuplicateRecordException if the username is taken
	 * @throws WriteFailureException if the update cannot be confirmed
	 * @throws ReadFailureException if retrieving the saved profile fails
	 */
	public UserProfile updateProfile(AccountPrincipal accountPrincipal, Optional<String> name, Optional<String> username) {
		UUID userId = accountPrincipal.userId().orElseThrow(MissingAccountException::new);
		if (name.isPresent() == username.isPresent()) {
			throw new IllegalArgumentException("Provide exactly one of name or username");
		}
		if (name.isPresent()) {
			userRepository.updateDisplayName(userId, name.get());
		} else {
			userRepository.updateUsername(userId, username.orElseThrow());
		}
		return userRepository.findById(userId).orElseThrow(MissingAccountException::new);
	}
}
