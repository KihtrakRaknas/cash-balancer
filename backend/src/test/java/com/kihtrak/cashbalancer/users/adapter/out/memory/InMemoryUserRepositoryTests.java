package com.kihtrak.cashbalancer.users.adapter.out.memory;

import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.StaleRevisionException;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository.VersionedProfile;
import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class InMemoryUserRepositoryTests {

	private static final UUID USER_ID = UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e");
	private static final UUID OTHER_USER_ID = UUID.fromString("be4094b8-1a49-44cf-9441-df0370d7344c");
	private static final ExternalIdentity IDENTITY = new ExternalIdentity("issuer", "user");
	private static final ExternalIdentity OTHER_IDENTITY = new ExternalIdentity("issuer", "other");
	private static final ExternalIdentity SAME_SUBJECT_OTHER_ISSUER = new ExternalIdentity("other", IDENTITY.subject());
	private static final String VERIFIED_PHONE = "+12025550123";
	private static final String UPPERCASE_USERNAME = "ALICE";
	private static final UserProfile ORIGINAL_PROFILE = new UserProfile(
			USER_ID, "Alice", "alice", Optional.of(VERIFIED_PHONE), Optional.empty());
	private static final UserProfile DUPLICATE_USERNAME_PROFILE = new UserProfile(
			OTHER_USER_ID, "Bob", UPPERCASE_USERNAME, Optional.empty(), Optional.empty());
	private static final UserProfile UPDATED_PROFILE = new UserProfile(
			USER_ID, "Alice", "alex", Optional.of(VERIFIED_PHONE), Optional.empty());
	private static final UserProfile STALE_PROFILE = new UserProfile(
			USER_ID, "Alice", "bob", Optional.of(VERIFIED_PHONE), Optional.empty());
	private static final long INITIAL_REVISION = 1L;
	private static final VersionedProfile EXPECTED_UPDATED_PROFILE =
			new VersionedProfile(UPDATED_PROFILE, INITIAL_REVISION + 1);

	@InjectMocks
	private InMemoryUserRepository users;

	/** Verifies that the account ID resolves to the stored profile. */
	@Test
	void findByIdReturnsTheStoredProfile() {
		users.createUser(IDENTITY, ORIGINAL_PROFILE);

		assertThat(users.findById(USER_ID).orElseThrow().profile()).isEqualTo(ORIGINAL_PROFILE);
	}

	/** Verifies that username lookup ignores capitalization. */
	@Test
	void findByUsernameIgnoresCase() {
		users.createUser(IDENTITY, ORIGINAL_PROFILE);

		assertThat(users.findByUsername(UPPERCASE_USERNAME)).contains(USER_ID);
	}

	/** Verifies that a verified phone number resolves to its owner. */
	@Test
	void findByVerifiedPhoneReturnsTheOwner() {
		users.createUser(IDENTITY, ORIGINAL_PROFILE);

		assertThat(users.findByVerifiedPhone(VERIFIED_PHONE)).contains(USER_ID);
	}

	@Nested
	class FindByIdentity {

		/** Verifies that the registered identity resolves to its account. */
		@Test
		void returnsLinkedAccount() {
			users.createUser(IDENTITY, ORIGINAL_PROFILE);

			assertThat(users.findByIdentity(IDENTITY)).contains(USER_ID);
		}

		/** Verifies that the same subject from another issuer has no linked account. */
		@Test
		void differentIssuerReturnsEmpty() {
			users.createUser(IDENTITY, ORIGINAL_PROFILE);

			assertThat(users.findByIdentity(SAME_SUBJECT_OTHER_ISSUER)).isEmpty();
		}
	}

	/** Verifies that account deletion releases the linked identity. */
	@Test
	void deleteUserReleasesIdentity() {
		users.createUser(IDENTITY, ORIGINAL_PROFILE);

		users.deleteUser(USER_ID);

		assertThat(users.findByIdentity(IDENTITY)).isEmpty();
	}

	/** Verifies that a second account cannot claim a case variant of an existing username. */
	@Test
	void createUserRejectsDuplicateUsernameIgnoringCase() {
		users.createUser(IDENTITY, ORIGINAL_PROFILE);

		assertThatThrownBy(() -> users.createUser(OTHER_IDENTITY, DUPLICATE_USERNAME_PROFILE))
				.isInstanceOf(DuplicateRecordException.class);
	}

	@Nested
	class UpdateUser {

		/** Verifies that an update saves the replacement profile and advances its revision. */
		@Test
		void updateAdvancesTheProfileRevision() {
			users.createUser(IDENTITY, ORIGINAL_PROFILE);

			users.updateUser(UPDATED_PROFILE, INITIAL_REVISION);

			assertThat(users.findById(USER_ID)).contains(EXPECTED_UPDATED_PROFILE);
		}

		/** Verifies that a stale write preserves the latest profile and revision. */
		@Test
		void staleUpdateCannotOverwriteANewerProfile() {
			users.createUser(IDENTITY, ORIGINAL_PROFILE);
			users.updateUser(UPDATED_PROFILE, INITIAL_REVISION);

			assertThatThrownBy(() -> users.updateUser(STALE_PROFILE, INITIAL_REVISION))
					.isInstanceOf(StaleRevisionException.class);
			assertThat(users.findById(USER_ID)).contains(EXPECTED_UPDATED_PROFILE);
		}

		/** Verifies that an update using the revision of a deleted account fails. */
		@Test
		void updateCannotRecreateADeletedUser() {
			users.createUser(IDENTITY, ORIGINAL_PROFILE);
			users.deleteUser(USER_ID);

			assertThatThrownBy(() -> users.updateUser(UPDATED_PROFILE, INITIAL_REVISION))
					.isInstanceOf(StaleRevisionException.class);
		}
	}
}
