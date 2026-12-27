package com.kihtrak.cashbalancer.users.application;

import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class ProfileService {

	private final UserRepository users;

	public ProfileService(UserRepository users) {
		this.users = users;
	}

	/**
	 * Looks up the signed-in user's profile.
	 *
	 * @param caller authenticated identity and its account mapping
	 * @return the caller's profile, or empty before registration or after deletion
	 * @throws ReadFailureException if the profile lookup fails
	 */
	public Optional<UserProfile> findProfile(AccountPrincipal caller) {
		return caller.userId().flatMap(users::findById).map(UserRepository.VersionedProfile::profile);
	}
}
