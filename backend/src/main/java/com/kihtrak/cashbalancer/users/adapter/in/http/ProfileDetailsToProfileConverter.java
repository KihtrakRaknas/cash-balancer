package com.kihtrak.cashbalancer.users.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.Profile;
import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import com.kihtrak.cashbalancer.users.application.ProfileDetails;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

/** Adds temporary image access to the account owner's HTTP response. */
@Component
final class ProfileDetailsToProfileConverter implements Converter<ProfileDetails, Profile> {

	private final Converter<UserProfile, Profile> userProfileToProfileConverter;

	ProfileDetailsToProfileConverter(Converter<UserProfile, Profile> userProfileToProfileConverter) {
		this.userProfileToProfileConverter = userProfileToProfileConverter;
	}

	@Override
	public Profile convert(ProfileDetails details) {
		Profile profile = userProfileToProfileConverter.convert(details.profile());
		if (details.imageDownload().isPresent()) {
			ImageDownload download = details.imageDownload().get();
			profile.setImageUrl(download.url());
			profile.setImageUrlExpiresAt(download.expiresAt());
		}
		return profile;
	}
}
