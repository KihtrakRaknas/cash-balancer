package com.kihtrak.cashbalancer.users.domain;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Stored account details.
 *
 * @param userId permanent account ID
 * @param name display name
 * @param username unique lowercase username
 * @param verifiedPhone optional verified phone number
 * @param imageKey optional profile image storage key
 */
public record UserProfile(UUID userId, String name, String username,
		Optional<String> verifiedPhone, Optional<String> imageKey) {

	public UserProfile {
		username = username.toLowerCase(Locale.ROOT);
	}
}
