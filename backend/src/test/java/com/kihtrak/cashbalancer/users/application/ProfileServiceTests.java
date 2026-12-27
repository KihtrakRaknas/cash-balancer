package com.kihtrak.cashbalancer.users.application;

import com.kihtrak.cashbalancer.shared.application.exception.MissingAccountException;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository;
import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
}
