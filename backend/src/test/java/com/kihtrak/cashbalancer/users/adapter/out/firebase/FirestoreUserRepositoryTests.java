package com.kihtrak.cashbalancer.users.adapter.out.firebase;

import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.FieldPath;
import com.google.cloud.firestore.FieldValue;
import com.kihtrak.cashbalancer.infrastructure.firebase.FirestoreTestSupport;
import com.kihtrak.cashbalancer.infrastructure.firebase.MockFirestore;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.MissingAccountException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.users.application.port.out.DeviceRepository;
import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class FirestoreUserRepositoryTests extends FirestoreTestSupport {

	private final DocumentSnapshotToUserProfileConverter documentSnapshotToUserProfileConverter =
			new DocumentSnapshotToUserProfileConverter();
	private final UserDocumentToMapConverter userDocumentToMapConverter =
			new UserDocumentToMapConverter();
	private FirestoreUserRepository firestoreUserRepository;
	private FirestoreDeviceRepository firestoreDeviceRepository;

	private static final UUID DEVICE_ID = UUID.fromString("2be8a631-fdae-4afd-ae38-e40b890c1f81");
	private static final DeviceRepository.Registration DEVICE =
			new DeviceRepository.Registration(DEVICE_ID, "ios", "token");

	private static final UUID ID = UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e");
	private static final UUID OTHER_ID = UUID.fromString("be4094b8-1a49-44cf-9441-df0370d7344c");
	private static final ExternalIdentity OTHER_IDENTITY = new ExternalIdentity("issuer", "other");
	private static final ExternalIdentity IDENTITY = new ExternalIdentity("https://issuer.example/test", "user/" + ID);
	private static final String USERNAME = "Alice_test";
	private static final String PHONE = "+12025550123";
	private static final UserProfile ORIGINAL = new UserProfile(ID, "Alice", USERNAME, Optional.of(PHONE),
			Optional.of("photo"));

	private static final UserProfile EXPECTED_USERNAME_CHANGE = new UserProfile(
			ID, ORIGINAL.name(), "alex", ORIGINAL.verifiedPhone(), ORIGINAL.imageKey());
	private static final UserProfile EXPECTED_NAME_CHANGE = new UserProfile(
			ID, "Alicia", USERNAME, ORIGINAL.verifiedPhone(), ORIGINAL.imageKey());

	/** Constructs the user repository with the database selected for this test. */
	@BeforeEach
	void setUpRepository() {
		firestoreDeviceRepository = new FirestoreDeviceRepository(firestoreAtomicExecutor);
		firestoreUserRepository = new FirestoreUserRepository(
				firestoreAtomicExecutor, documentSnapshotToUserProfileConverter, userDocumentToMapConverter);
	}

	@Nested
	class FindById {

		@Test
		void returnsStoredProfile() {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			assertThat(firestoreUserRepository.findById(ID)).contains(ORIGINAL);
		}

		@Test
		void missingProfileReturnsEmpty() {
			assertThat(firestoreUserRepository.findById(ID)).isEmpty();
		}
	}

	@Nested
	class FindByUsername {

		@Test
		void rejectsMalformedOwnerId() throws Exception {
			firestoreForInjection.collection("users").document("invalid")
					.set(Map.of("username", ORIGINAL.username())).get();

			assertThatThrownBy(() -> firestoreUserRepository.findByUsername(USERNAME))
					.isInstanceOf(ReadFailureException.class).hasCauseInstanceOf(IllegalArgumentException.class);
		}

		@Test
		void ignoresCase() {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			assertThat(firestoreUserRepository.findByUsername(USERNAME.toUpperCase(Locale.ROOT))).contains(ID);
		}

		@Test
		void unknownValueReturnsEmpty() {
			assertThat(firestoreUserRepository.findByUsername(USERNAME.toUpperCase(Locale.ROOT))).isEmpty();
		}
	}

	@Nested
	class FindByVerifiedPhone {

		@Test
		void returnsPhoneOwner() {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			assertThat(firestoreUserRepository.findByVerifiedPhone(PHONE)).contains(ID);
		}

		@Test
		void unknownValueReturnsEmpty() {
			assertThat(firestoreUserRepository.findByVerifiedPhone(PHONE)).isEmpty();
		}
	}

	@Nested
	class FindByIdentity {

		@Test
		void returnsLinkedAccount() {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			assertThat(firestoreUserRepository.findByIdentity(IDENTITY)).contains(ID);
		}

		@Test
		void differentSubjectReturnsEmpty() {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			assertThat(firestoreUserRepository.findByIdentity(new ExternalIdentity(IDENTITY.issuer(), "other"))).isEmpty();
		}

		@Test
		void differentIssuerReturnsEmpty() {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			assertThat(firestoreUserRepository.findByIdentity(new ExternalIdentity("other", IDENTITY.subject()))).isEmpty();
		}
	}

	@Nested
	class CreateUser {

		@Test
		void storesALowercaseUsername() {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			assertThat(firestoreUserRepository.findById(ID).orElseThrow().username()).isEqualTo("alice_test");
		}

		@Test
		void duplicateIdentityDoesNotReserveAnotherUsername() {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			UserProfile other = profile(UUID.randomUUID(), "other" + USERNAME);

			assertThatThrownBy(() -> firestoreUserRepository.createUser(IDENTITY, other)).isInstanceOf(DuplicateRecordException.class);
			assertThat(firestoreUserRepository.findByUsername(other.username())).isEmpty();
			assertThat(firestoreUserRepository.findById(other.userId())).isEmpty();
		}

		@Test
		void duplicatePhoneRejectsRegistration() {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			UserProfile other = new UserProfile(OTHER_ID, "Bob", "bob", Optional.of(PHONE), Optional.empty());

			assertThatThrownBy(() -> firestoreUserRepository.createUser(OTHER_IDENTITY, other))
					.isInstanceOf(DuplicateRecordException.class);
			assertThat(firestoreUserRepository.findById(OTHER_ID)).isEmpty();
		}

		@Test
		void duplicateUserIdCannotOverwriteAProfile() {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			ExternalIdentity other = new ExternalIdentity(IDENTITY.issuer(), "second" + ID);

			assertThatThrownBy(() -> firestoreUserRepository.createUser(other, profile(ID, "other" + USERNAME)))
					.isInstanceOf(DuplicateRecordException.class);
			assertThat(firestoreUserRepository.findByIdentity(other)).isEmpty();
			assertThat(firestoreUserRepository.findById(ID)).contains(ORIGINAL);
		}

		@Test
		void competingRegistrationsHaveOneWinner() throws Exception {
			UserProfile other = profile(UUID.randomUUID(), USERNAME.toUpperCase(Locale.ROOT));
			CountDownLatch start = new CountDownLatch(1);
			try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
				Future<Boolean> first = executor.submit(() -> register(start, ORIGINAL));
				Future<Boolean> second = executor.submit(() -> register(start, other));
				start.countDown();
				assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
			}
			UUID winner = firestoreUserRepository.findByUsername(USERNAME).orElseThrow();
			assertThat(winner).isIn(ID, other.userId());
			assertThat(firestoreUserRepository.findById(winner.equals(ID) ? other.userId() : ID)).isEmpty();
		}
	}

	@Nested
	class UpdateUsername {

		/** Verifies username changes preserve the phone and photo. */
		@Test
		void changesOnlyUsername() {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			firestoreUserRepository.updateUsername(ID, "Alex");

			assertThat(firestoreUserRepository.findById(ID)).contains(EXPECTED_USERNAME_CHANGE);
			assertThat(firestoreUserRepository.findByUsername(USERNAME)).isEmpty();
		}

		/** Verifies that capitalization alone causes no ownership conflict. */
		@Test
		void changingOnlyUsernameCaseRetainsOwnership() {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			firestoreUserRepository.updateUsername(ID, USERNAME.toUpperCase(Locale.ROOT));

			assertThat(firestoreUserRepository.findByUsername(USERNAME)).contains(ID);
		}

		/** Verifies a username conflict leaves the profile unchanged. */
		@Test
		void conflictingUsernamePreservesTheOriginalProfile() {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			UserProfile other = profile(OTHER_ID, "bob");
			firestoreUserRepository.createUser(OTHER_IDENTITY, other);

			assertThatThrownBy(() -> firestoreUserRepository.updateUsername(OTHER_ID, USERNAME))
					.isInstanceOf(DuplicateRecordException.class);
			assertThat(firestoreUserRepository.findById(OTHER_ID)).contains(other);
		}

		/** Verifies a missing account cannot claim a username. */
		@Test
		void rejectsMissingAccount() {
			assertThatThrownBy(() -> firestoreUserRepository.updateUsername(ID, "Alex"))
					.isInstanceOf(MissingAccountException.class);
		}
	}

	@Nested
	class UpdateDisplayName {

		/** Neither standalone write path may bypass a service-level rollback. */
		@Test
		void rollsBackNameAndDeviceTogether() throws Exception {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			IllegalStateException failure = new IllegalStateException("Cancelled");

			assertThatThrownBy(() -> firestoreAtomicExecutor.executeAtomically(() -> {
				firestoreUserRepository.updateDisplayName(ID, "Alicia");
				firestoreDeviceRepository.register(ID, DEVICE);
				throw failure;
			})).isSameAs(failure);

			assertThat(firestoreUserRepository.findById(ID)).contains(ORIGINAL);
			DocumentReference device = firestoreForInjection.collection("devices").document(DEVICE_ID.toString());
			assertThat(device.get().get().exists()).isFalse();
		}

		/** Verifies a display name update writes one field without reading back the document. */
		@Test
		void updatesDisplayNameDirectly() {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);

			firestoreUserRepository.updateDisplayName(ID, "Alicia");

			if (mockStore.isPresent()) {
				DocumentReference user = firestoreForInjection.collection("users").document(ID.toString());
				verify(firestoreForInjection).batch();
				verify(user, never()).get();
			}
			assertThat(firestoreUserRepository.findById(ID)).contains(EXPECTED_NAME_CHANGE);
		}

		/** Verifies a name change preserves fields outside the profile mapping. */
		@Test
		void nameUpdatePreservesUnmappedFields() throws Exception {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			DocumentReference user = firestoreForInjection.collection("users").document(ID.toString());
			firestoreForInjection.runTransaction(tx -> {
				tx.update(user, Map.of("extra", "keep"));
				return true;
			}).get();

			firestoreUserRepository.updateDisplayName(ID, "Alicia");

			DocumentSnapshot saved = user.get().get();
			assertThat(saved.getString("name")).isEqualTo("Alicia");
			assertThat(saved.getString("extra")).isEqualTo("keep");
			assertThat(saved.getLong("revision")).isNull();
		}

		/** Verifies that independent edits survive overlapping requests. */
		@Test
		void concurrentPhotoAndNameUpdatesPreserveBothChanges() throws Exception {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			CountDownLatch start = new CountDownLatch(1);
			try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
				Future<Void> name = executor.submit(() -> {
					start.await();
					firestoreUserRepository.updateDisplayName(ID, "Alicia");
					return null;
				});
				Future<Optional<String>> photo = executor.submit(() -> {
					start.await();
					return firestoreUserRepository.updateProfileImage(ID, Optional.empty());
				});
				start.countDown();
				name.get();
				assertThat(photo.get()).isEqualTo(ORIGINAL.imageKey());
			}
			assertThat(firestoreUserRepository.findById(ID)).contains(
					new UserProfile(ID, "Alicia", USERNAME, Optional.of(PHONE), Optional.empty()));
		}

		/** A missing profile fails the outer commit. */
		@Test
		void reportsCommitFailureForMissingAccount() {
			assertThatThrownBy(() -> firestoreAtomicExecutor.executeAtomically(() ->
					firestoreUserRepository.updateDisplayName(ID, "Alicia")))
					.isInstanceOf(WriteFailureException.class);
		}

		/** Verifies that a direct update cannot recreate a deleted profile. */
		@Test
		void deletedProfileCannotBeUpdated() {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			firestoreUserRepository.deleteUser(ID);
			assertThatThrownBy(() -> firestoreUserRepository.updateDisplayName(ID, "Alicia"))
					.isInstanceOf(MissingAccountException.class);
		}
	}

	@Nested
	class UpdateProfileImage {

		/** Verifies the replaced key is returned for cleanup. */
		@Test
		void replacesImage() {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			Optional<String> previous = firestoreUserRepository.updateProfileImage(ID, Optional.of("new"));

			assertThat(previous).isEqualTo(ORIGINAL.imageKey());
			assertThat(firestoreUserRepository.findById(ID).orElseThrow().imageKey()).contains("new");
		}

		/** Verifies clearing an image releases the old key. */
		@Test
		void removesImage() {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			firestoreUserRepository.updateProfileImage(ID, Optional.of("new"));

			assertThat(firestoreUserRepository.updateProfileImage(ID, Optional.empty())).contains("new");
			assertThat(firestoreUserRepository.findById(ID).orElseThrow().imageKey()).isEmpty();
		}

		/** Verifies an image update cannot create an account. */
		@Test
		void rejectsMissingAccount() {
			assertThatThrownBy(() -> firestoreUserRepository.updateProfileImage(ID, Optional.of("new")))
					.isInstanceOf(MissingAccountException.class);
		}
	}

	@Nested
	class DeleteUser {

		@Test
		void releasesEveryIdentifier() {
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			firestoreUserRepository.deleteUser(ID);

			assertThat(firestoreUserRepository.findById(ID)).isEmpty();
			assertThat(firestoreUserRepository.findByIdentity(IDENTITY)).isEmpty();
			assertThat(firestoreUserRepository.findByUsername(USERNAME)).isEmpty();
			assertThat(firestoreUserRepository.findByVerifiedPhone(PHONE)).isEmpty();
		}

		@Test
		void deletionRemovesDevicesAndPreservesGroupObligations() throws Exception {
			if (mockStore.isPresent()) {
				verifyCleanupWrites(mockStore.orElseThrow());
				return;
			}
			firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
			String participant = ID.toString();
			DocumentReference device = firestoreForInjection.collection("devices").document();
			device.create(Map.of("userId", participant, "token", "token")).get();
			DocumentReference group = firestoreForInjection.collection("groups").document();
			Map<String, Object> member = Map.of("active", true, "placeholder", false);
			group.create(Map.of("revision", 1, "accountIds", List.of(participant), "archivedBy", List.of(participant),
					"members", Map.of(participant, member), "balances", Map.of(participant, 250L))).get();

			firestoreUserRepository.deleteUser(ID);

			assertThat(device.get().get().exists()).isFalse();
			DocumentSnapshot saved = group.get().get();
			assertThat(saved.get(FieldPath.of("members", participant)))
					.isEqualTo(Map.of("name", "Deleted User", "active", true, "placeholder", true));
			assertThat(saved.get("balances")).isEqualTo(Map.of(participant, 250L));
			assertThat(saved.get("accountIds")).isEqualTo(List.of());
			assertThat(saved.get("archivedBy")).isEqualTo(List.of());
			assertThat(saved.getLong("revision")).isEqualTo(2L);
		}
	}

	private void verifyCleanupWrites(MockFirestore store) {
		DocumentReference device = store.matchingDocument("devices");
		DocumentReference group = store.matchingDocument("groups");
		String participant = ID.toString();
		firestoreUserRepository.createUser(IDENTITY, ORIGINAL);
		firestoreUserRepository.deleteUser(ID);

		verify(mockDatabase.collection("devices")).whereEqualTo("userId", participant);
		verify(mockDatabase.collection("groups")).whereArrayContains("accountIds", participant);
		verify(store.transaction()).delete(device);
		verify(store.transaction()).update(group,
				FieldPath.of("members", participant, "name"), "Deleted User",
				FieldPath.of("members", participant, "placeholder"), true,
				FieldPath.of("accountIds"), FieldValue.arrayRemove(participant),
				FieldPath.of("archivedBy"), FieldValue.arrayRemove(participant),
				FieldPath.of("revision"), FieldValue.increment(1));
	}

	private boolean register(CountDownLatch start, UserProfile profile) throws InterruptedException {
		start.await();
		try {
			firestoreUserRepository.createUser(new ExternalIdentity("issuer", profile.userId().toString()), profile);
			return true;
		} catch (DuplicateRecordException taken) {
			return false;
		}
	}

	private UserProfile profile(UUID userId, String name) {
		return new UserProfile(userId, "Name", name, Optional.empty(), Optional.empty());
	}
}
