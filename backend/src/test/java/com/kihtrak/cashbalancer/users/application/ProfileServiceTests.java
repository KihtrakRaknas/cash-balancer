package com.kihtrak.cashbalancer.users.application;

import com.kihtrak.cashbalancer.shared.application.ImageService;
import com.kihtrak.cashbalancer.shared.application.ImageType;
import com.kihtrak.cashbalancer.shared.application.exception.MissingAccountException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.shared.application.port.out.ImageStorage;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository;
import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileServiceTests {

	private static final UUID USER_ID = UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e");
	private static final ExternalIdentity IDENTITY = new ExternalIdentity("issuer", "subject");
	private static final UserProfile USER = new UserProfile(
			USER_ID, "Alice", "alice", Optional.empty(), Optional.empty());
	private static final AccountPrincipal REGISTERED_PRINCIPAL =
			new AccountPrincipal(IDENTITY, Optional.of(USER_ID), Optional.empty());
	private static final AccountPrincipal UNREGISTERED_PRINCIPAL =
			new AccountPrincipal(IDENTITY, Optional.empty(), Optional.empty());

	private static final String PREVIOUS_KEY = "profiles/old.jpg";
	private static final String NEW_KEY = "profiles/new.jpg";

	@Mock
	private ImageService imageService;

	@Mock
	private ImageStorage imageStorage;

	@Mock
	private UserRepository userRepository;

	@InjectMocks
	private ProfileService profileService;

	@Nested
	class FindProfile {

		@Test
		void unregisteredPrincipalNeedsNoProfileLookup() {
			assertThat(profileService.findProfile(UNREGISTERED_PRINCIPAL)).isEmpty();
			verifyNoInteractions(userRepository);
		}

		@Test
		void returnsTheAuthenticatedUsersProfile() {
			when(userRepository.findById(USER_ID)).thenReturn(Optional.of(USER));

			assertThat(profileService.findProfile(REGISTERED_PRINCIPAL)).contains(USER);
		}
	}

	@Nested
	class UpdateProfile {

		/** Verifies a display name edit returns the stored account. */
		@Test
		void updatesDisplayName() {
			when(userRepository.findById(USER_ID)).thenReturn(Optional.of(USER));

			UserProfile saved = profileService.updateProfile(REGISTERED_PRINCIPAL, Optional.of(USER.name()), Optional.empty());

			verify(userRepository).updateDisplayName(USER_ID, USER.name());
			assertThat(saved).isEqualTo(USER);
		}

		/** Verifies the stored lowercase username is returned to the caller. */
		@Test
		void updatesUsername() {
			when(userRepository.findById(USER_ID)).thenReturn(Optional.of(USER));

			UserProfile saved = profileService.updateProfile(REGISTERED_PRINCIPAL, Optional.empty(), Optional.of("Alice"));

			verify(userRepository).updateUsername(USER_ID, "Alice");
			assertThat(saved).isEqualTo(USER);
		}

		/** Verifies that a two-field patch cannot partially update a profile. */
		@Test
		void rejectsBothFieldsBeforeWriting() {
			assertThatThrownBy(() -> profileService.updateProfile(REGISTERED_PRINCIPAL,
					Optional.of(USER.name()), Optional.of(USER.username())))
					.isInstanceOf(IllegalArgumentException.class);
			verifyNoInteractions(userRepository);
		}

		/** Verifies an empty patch is rejected before accessing storage. */
		@Test
		void rejectsEmptyPatch() {
			assertThatThrownBy(() -> profileService.updateProfile(REGISTERED_PRINCIPAL, Optional.empty(), Optional.empty()))
					.isInstanceOf(IllegalArgumentException.class);
			verifyNoInteractions(userRepository);
		}

		/** Verifies that an identity without an account cannot edit a profile. */
		@Test
		void requiresAccount() {
			assertThatThrownBy(() -> profileService.updateProfile(UNREGISTERED_PRINCIPAL, Optional.of(USER.name()), Optional.empty()))
					.isInstanceOf(MissingAccountException.class);
			verifyNoInteractions(userRepository);
		}
	}

	@Nested
	class UpdateProfileImage {

		private final InputStream input = InputStream.nullInputStream();

		private void prepareUpload() throws IOException {
			byte[] sanitized = {1, 2};
			when(imageService.sanitizeJpeg(input)).thenReturn(sanitized);
			when(imageStorage.uploadJpegImage(ImageType.PROFILE, sanitized)).thenReturn(NEW_KEY);
		}

		/** Verifies the sanitized upload becomes the first profile image. */
		@Test
		void savesNewKey() throws IOException {
			prepareUpload();

			profileService.updateProfileImage(REGISTERED_PRINCIPAL, input);

			verify(userRepository).updateProfileImage(USER_ID, Optional.of(NEW_KEY));
			verify(imageStorage, never()).deleteImage(org.mockito.ArgumentMatchers.anyString());
		}

		/** Verifies replacement removes the object returned by the atomic update. */
		@Test
		void deletesPreviousImage() throws IOException {
			prepareUpload();
			when(userRepository.updateProfileImage(USER_ID, Optional.of(NEW_KEY))).thenReturn(Optional.of(PREVIOUS_KEY));

			profileService.updateProfileImage(REGISTERED_PRINCIPAL, input);

			verify(imageStorage).deleteImage(PREVIOUS_KEY);
		}

		/** Verifies a rejected upload leaves storage untouched. */
		@Test
		void rejectsInvalidJpeg() throws IOException {
			when(imageService.sanitizeJpeg(input)).thenThrow(new ImageService.InvalidImageException());

			assertThatThrownBy(() -> profileService.updateProfileImage(REGISTERED_PRINCIPAL, input))
					.isInstanceOf(ImageService.InvalidImageException.class);

			verifyNoInteractions(imageStorage, userRepository);
		}

		/** Verifies a failed upload leaves the stored profile unchanged. */
		@Test
		void uploadFailurePreventsProfileUpdate() throws IOException {
			byte[] sanitized = {1, 2};
			when(imageService.sanitizeJpeg(input)).thenReturn(sanitized);
			when(imageStorage.uploadJpegImage(ImageType.PROFILE, sanitized))
					.thenThrow(new WriteFailureException("upload failed", new IOException()));

			assertThatThrownBy(() -> profileService.updateProfileImage(REGISTERED_PRINCIPAL, input))
					.isInstanceOf(WriteFailureException.class);

			verifyNoInteractions(userRepository);
		}

		/** Verifies account deletion during upload triggers cleanup. */
		@Test
		void removesUnusedUpload() throws IOException {
			prepareUpload();
			when(userRepository.updateProfileImage(USER_ID, Optional.of(NEW_KEY))).thenThrow(new MissingAccountException());

			assertThatThrownBy(() -> profileService.updateProfileImage(REGISTERED_PRINCIPAL, input))
					.isInstanceOf(MissingAccountException.class);

			verify(imageStorage).deleteImage(NEW_KEY);
		}

		/** Verifies a timeout cannot cause deletion of a potentially referenced image. */
		@Test
		void retainsUploadWhenCommitIsUncertain() throws IOException {
			prepareUpload();
			when(userRepository.updateProfileImage(USER_ID, Optional.of(NEW_KEY)))
					.thenThrow(new WriteFailureException("timeout", new IOException()));

			assertThatThrownBy(() -> profileService.updateProfileImage(REGISTERED_PRINCIPAL, input))
					.isInstanceOf(WriteFailureException.class);

			verify(imageStorage, never()).deleteImage(NEW_KEY);
		}

		/** Verifies cleanup failure leaves a successful replacement intact. */
		@Test
		void toleratesCleanupFailure() throws IOException {
			prepareUpload();
			when(userRepository.updateProfileImage(USER_ID, Optional.of(NEW_KEY))).thenReturn(Optional.of(PREVIOUS_KEY));
			doThrow(new WriteFailureException("delete failed", new IOException())).when(imageStorage).deleteImage(PREVIOUS_KEY);

			profileService.updateProfileImage(REGISTERED_PRINCIPAL, input);

			verify(imageStorage, never()).deleteImage(NEW_KEY);
		}
	}
	@Nested
	class DeleteProfileImage {

		/** Deletes the object previously referenced by the profile. */
		@Test
		void deletesPreviousImage() {
			when(userRepository.updateProfileImage(USER_ID, Optional.empty())).thenReturn(Optional.of(PREVIOUS_KEY));

			profileService.deleteProfileImage(REGISTERED_PRINCIPAL);

			verify(imageStorage).deleteImage(PREVIOUS_KEY);
		}

		/** An absent image requires no storage operation. */
		@Test
		void skipsStorageWhenImageIsAbsent() {
			when(userRepository.updateProfileImage(USER_ID, Optional.empty())).thenReturn(Optional.empty());

			profileService.deleteProfileImage(REGISTERED_PRINCIPAL);

			verifyNoInteractions(imageStorage);
		}

		/** Rejects an identity without a registered account. */
		@Test
		void rejectsUnregisteredIdentity() {
			assertThatThrownBy(() -> profileService.deleteProfileImage(UNREGISTERED_PRINCIPAL))
					.isInstanceOf(MissingAccountException.class);

			verifyNoInteractions(userRepository, imageStorage);
		}

		/** Preserves the object when the profile might still reference it. */
		@Test
		void skipsStorageWhenUpdateFails() {
			when(userRepository.updateProfileImage(USER_ID, Optional.empty()))
					.thenThrow(new WriteFailureException("timeout", new IOException()));

			assertThatThrownBy(() -> profileService.deleteProfileImage(REGISTERED_PRINCIPAL))
					.isInstanceOf(WriteFailureException.class);

			verifyNoInteractions(imageStorage);
		}

		/** A failed cleanup does not invalidate a committed profile change. */
		@Test
		void toleratesCleanupFailure() {
			when(userRepository.updateProfileImage(USER_ID, Optional.empty())).thenReturn(Optional.of(PREVIOUS_KEY));
			doThrow(new WriteFailureException("delete failed", new IOException()))
					.when(imageStorage).deleteImage(PREVIOUS_KEY);

			profileService.deleteProfileImage(REGISTERED_PRINCIPAL);

			verify(imageStorage).deleteImage(PREVIOUS_KEY);
		}
	}
}
