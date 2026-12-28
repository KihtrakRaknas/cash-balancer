package com.kihtrak.cashbalancer.users.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.Profile;
import com.kihtrak.cashbalancer.generated.model.ProfileUpdate;
import com.kihtrak.cashbalancer.shared.application.exception.RecordNotFoundException;
import com.kihtrak.cashbalancer.users.application.AccountPrincipal;
import com.kihtrak.cashbalancer.users.application.ProfileDetails;
import com.kihtrak.cashbalancer.users.application.ProfileService;
import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockPart;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class ProfileControllerTests {

	private static final UUID USER_ID = UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e");
	private static final ExternalIdentity IDENTITY = new ExternalIdentity("issuer", "subject");
	private static final UserProfile USER = new UserProfile(
			USER_ID, "Alice", "alice", Optional.empty(), Optional.empty());
	private static final ProfileDetails PROFILE_DETAILS = new ProfileDetails(USER, Optional.empty());
	private static final AccountPrincipal ACCOUNT_PRINCIPAL =
			new AccountPrincipal(IDENTITY, Optional.of(USER_ID), Optional.empty());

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

	@AfterEach
	void clearIdentity() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void getProfileReturnsTheAuthenticatedUsersProfile() {
		SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(ACCOUNT_PRINCIPAL, "test"));
		when(profileService.findProfile(ACCOUNT_PRINCIPAL)).thenReturn(Optional.of(PROFILE_DETAILS));
		Profile profile = new Profile(USER_ID, USER.name(), USER.username());
		when(profileDetailsToProfileConverter.convert(PROFILE_DETAILS)).thenReturn(profile);

		ResponseEntity<Profile> response = profileController.getProfile();

		assertThat(response.getBody()).isSameAs(profile);
	}

	@Nested
	class UpdateProfile {

		/** Verifies an omitted username stays absent and the saved profile is returned. */
		@Test
		void updateProfileReturnsSavedProfile() {
			SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(ACCOUNT_PRINCIPAL, "test"));
			when(profileService.updateProfile(ACCOUNT_PRINCIPAL, Optional.of(USER.name()), Optional.empty())).thenReturn(PROFILE_DETAILS);
			Profile expected = new Profile(USER_ID, USER.name(), USER.username());
			when(profileDetailsToProfileConverter.convert(PROFILE_DETAILS)).thenReturn(expected);

			ResponseEntity<Profile> response = profileController.updateProfile(new ProfileUpdate().name(USER.name()));

			assertThat(response.getBody()).isSameAs(expected);
		}

		/** Verifies the HTTP response when the profile disappears after authentication. */
		@Test
		void returnsNotFoundForMissingRecord() throws Exception {
			SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(ACCOUNT_PRINCIPAL, "test"));
			when(profileService.updateProfile(ACCOUNT_PRINCIPAL, Optional.of(USER.name()), Optional.empty()))
					.thenThrow(new RecordNotFoundException("User not found"));

			MockMvcBuilders.standaloneSetup(profileController).build()
					.perform(patch("/api/v1/users/me").contentType("application/merge-patch+json")
							.content("{\"name\":\"Alice\"}"))
					.andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		}
	}

	/** Verifies the authenticated upload returns an empty success response. */
	@Test
	void putProfileImageReturnsNoContent() throws Exception {
		SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(ACCOUNT_PRINCIPAL, "test"));
		InputStream input = InputStream.nullInputStream();
		when(httpServletRequest.getParts()).thenReturn(List.of(new MockPart("image", new byte[0])));
		when(image.getInputStream()).thenReturn(input);

		ResponseEntity<Void> response = profileController.putProfileImage(image);

		verify(profileService).updateProfileImage(ACCOUNT_PRINCIPAL, input);
		assertThat(response.getStatusCode().value()).isEqualTo(204);
		assertThat(response.getBody()).isNull();
	}
	/** Verifies deletion targets the authenticated account and returns no content. */
	@Test
	void deleteProfileImageReturnsNoContent() {
		SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(ACCOUNT_PRINCIPAL, "test"));

		ResponseEntity<Void> response = profileController.deleteProfileImage();

		verify(profileService).deleteProfileImage(ACCOUNT_PRINCIPAL);
		assertThat(response.getStatusCode().value()).isEqualTo(204);
		assertThat(response.getBody()).isNull();
	}
}
