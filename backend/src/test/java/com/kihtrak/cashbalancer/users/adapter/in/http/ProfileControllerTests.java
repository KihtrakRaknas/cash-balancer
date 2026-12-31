package com.kihtrak.cashbalancer.users.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.Profile;
import com.kihtrak.cashbalancer.generated.model.ProfileUpdate;
import com.kihtrak.cashbalancer.shared.application.exception.RecordNotFoundException;
import com.kihtrak.cashbalancer.users.application.ProfileDetails;
import com.kihtrak.cashbalancer.users.application.ProfileService;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockPart;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileControllerTests {

	private static final UUID USER_ID = UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e");
	private static final UserProfile USER = new UserProfile(
			USER_ID, "Alice", "alice", Optional.empty(), Optional.empty());
	private static final ProfileDetails PROFILE_DETAILS = new ProfileDetails(USER, Optional.empty());

	@Mock
	private HttpServletRequest httpServletRequest;

	@Mock
	private MultipartFile image;

	@Mock
	private ProfileService profileService;

	@Mock
	private Converter<ProfileDetails, Profile> profileDetailsToProfileConverter;

	@InjectMocks
	private ProfileController profileController;

	/** The profile belongs to the authenticated account. */
	@Test
	void getProfileReturnsTheAuthenticatedUsersProfile() {
		when(profileService.findProfile(USER_ID)).thenReturn(Optional.of(PROFILE_DETAILS));
		Profile profile = new Profile(USER_ID, USER.name(), USER.username());
		when(profileDetailsToProfileConverter.convert(PROFILE_DETAILS)).thenReturn(profile);

		ResponseEntity<Profile> response = profileController.getProfile(USER_ID);

		assertThat(response.getBody()).isSameAs(profile);
	}

	@Nested
	class UpdateProfile {

		/** Verifies an omitted username stays absent and the saved profile is returned. */
		@Test
		void updateProfileReturnsSavedProfile() {
			when(profileService.updateProfile(USER_ID, Optional.of(USER.name()), Optional.empty())).thenReturn(PROFILE_DETAILS);
			Profile expected = new Profile(USER_ID, USER.name(), USER.username());
			when(profileDetailsToProfileConverter.convert(PROFILE_DETAILS)).thenReturn(expected);

			ResponseEntity<Profile> response = profileController.updateProfile(new ProfileUpdate().name(USER.name()), USER_ID);

			assertThat(response.getBody()).isSameAs(expected);
		}

		/** A profile that disappears after authentication propagates the missing record error. */
		@Test
		void propagatesMissingRecord() {
			ProfileUpdate patch = new ProfileUpdate().name(USER.name());
			when(profileService.updateProfile(USER_ID, Optional.of(USER.name()), Optional.empty()))
					.thenThrow(new RecordNotFoundException("User not found"));

			assertThatThrownBy(() -> profileController.updateProfile(patch, USER_ID))
					.isInstanceOf(RecordNotFoundException.class);
		}
	}

	/** Verifies the authenticated upload returns an empty success response. */
	@Test
	void putProfileImageReturnsNoContent() throws Exception {
		InputStream input = InputStream.nullInputStream();
		when(httpServletRequest.getParts()).thenReturn(List.of(new MockPart("image", new byte[0])));
		when(image.getInputStream()).thenReturn(input);

		ResponseEntity<Void> response = profileController.putProfileImage(image, USER_ID);

		verify(profileService).updateProfileImage(USER_ID, input);
		assertThat(response.getStatusCode().value()).isEqualTo(204);
		assertThat(response.getBody()).isNull();
	}
	/** Verifies deletion targets the authenticated account and returns no content. */
	@Test
	void deleteProfileImageReturnsNoContent() {
		ResponseEntity<Void> response = profileController.deleteProfileImage(USER_ID);

		verify(profileService).deleteProfileImage(USER_ID);
		assertThat(response.getStatusCode().value()).isEqualTo(204);
		assertThat(response.getBody()).isNull();
	}
}
