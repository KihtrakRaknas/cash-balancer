package com.kihtrak.cashbalancer.users.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.Profile;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

/** Converts a stored user profile to the account owner's HTTP response. */
@Component
final class UserProfileToProfileConverter implements Converter<UserProfile, Profile> {

	@Override
	public Profile convert(UserProfile user) {
		var profile = new Profile(user.userId(), user.name(), user.username());
		user.verifiedPhone().ifPresent(profile::setPhoneNumber);
		return profile;
	}
}
