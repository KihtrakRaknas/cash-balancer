package com.kihtrak.cashbalancer.users.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.Profile;
import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import com.kihtrak.cashbalancer.users.application.ProfileDetails;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.convert.converter.Converter;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileDetailsToProfileConverterTests {

	private static final UUID USER_ID = UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e");
	private static final UserProfile USER = new UserProfile(USER_ID, "Alice", "alice", Optional.empty(), Optional.empty());
	private static final UserProfile USER_WITH_IMAGE = new UserProfile(
			USER_ID, USER.name(), USER.username(), Optional.empty(), Optional.of("profiles/example.jpg"));
	private static final ImageDownload DOWNLOAD = new ImageDownload(
			URI.create("https://example.org/image"), OffsetDateTime.parse("2026-01-01T00:15:00Z"));
	private static final ProfileDetails WITH_IMAGE = new ProfileDetails(USER_WITH_IMAGE, Optional.of(DOWNLOAD));
	private static final ProfileDetails WITHOUT_IMAGE = new ProfileDetails(USER, Optional.empty());

	@Mock
	private Converter<UserProfile, Profile> userProfileToProfileConverter;

	@InjectMocks
	private ProfileDetailsToProfileConverter profileDetailsToProfileConverter;

	@Nested
	class Convert {

		/** Maps the temporary URL and its expiration together. */
		@Test
		void includesDownload() {
			when(userProfileToProfileConverter.convert(USER_WITH_IMAGE))
					.thenReturn(new Profile(USER_ID, USER.name(), USER.username()));

			Profile response = profileDetailsToProfileConverter.convert(WITH_IMAGE);

			assertThat(response.getImageUrl()).isEqualTo(DOWNLOAD.url());
			assertThat(response.getImageUrlExpiresAt()).isEqualTo(DOWNLOAD.expiresAt());
		}

		/** Leaves both download fields unset for profiles without an image. */
		@Test
		void omitsDownload() {
			when(userProfileToProfileConverter.convert(USER))
					.thenReturn(new Profile(USER_ID, USER.name(), USER.username()));

			Profile response = profileDetailsToProfileConverter.convert(WITHOUT_IMAGE);

			assertThat(response.getImageUrl()).isNull();
			assertThat(response.getImageUrlExpiresAt()).isNull();
		}
	}
}
