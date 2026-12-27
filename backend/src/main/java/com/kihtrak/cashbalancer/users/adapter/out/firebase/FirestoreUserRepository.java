package com.kihtrak.cashbalancer.users.adapter.out.firebase;

import com.google.api.gax.rpc.NotFoundException;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.QuerySnapshot;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.FieldPath;
import com.google.cloud.firestore.FieldValue;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Transaction;
import com.kihtrak.cashbalancer.infrastructure.firebase.FirestoreRepository;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.MissingAccountException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository;
import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutionException;

/** Checks indexed user fields inside the transaction that creates or updates a profile. */
@Repository
@Profile("!local")
class FirestoreUserRepository extends FirestoreRepository implements UserRepository {

	private final CollectionReference users;
	private final DocumentSnapshotToUserProfileConverter documentSnapshotToUserProfileConverter;
	private final UserDocumentToMapConverter userDocumentToMapConverter;

	FirestoreUserRepository(Firestore firestore,
			DocumentSnapshotToUserProfileConverter documentSnapshotToUserProfileConverter,
			UserDocumentToMapConverter userDocumentToMapConverter) {
		super(firestore);
		this.documentSnapshotToUserProfileConverter = documentSnapshotToUserProfileConverter;
		this.userDocumentToMapConverter = userDocumentToMapConverter;
		users = firestore.collection("users");
	}

	@Override
	public Optional<UserProfile> findById(UUID userId) {
		return read(() -> {
			DocumentSnapshot document = users.document(userId.toString()).get().get();
			if (!document.exists()) {
				return Optional.empty();
			}
			return Optional.of(documentSnapshotToUserProfileConverter.convert(document));
		});
	}

	@Override
	public Optional<UUID> findByUsername(String username) {
		Query query = users.whereEqualTo("username", username.toLowerCase(Locale.ROOT));
		return getOwnerUuid(query);
	}

	@Override
	public Optional<UUID> findByVerifiedPhone(String phoneNumber) {
		Query query = users.whereEqualTo("verifiedPhone", phoneNumber);
		return getOwnerUuid(query);
	}

	@Override
	public Optional<UUID> findByIdentity(ExternalIdentity identity) {
		Query query = buildIdentityQuery(identity);
		return getOwnerUuid(query);
	}

	private Query buildIdentityQuery(ExternalIdentity identity) {
		return users.whereEqualTo("identityIssuer", identity.issuer())
				.whereEqualTo("identitySubject", identity.subject());
	}

	private Optional<UUID> getOwnerUuid(Query query) {
		return read(() -> query.limit(1).get().get().getDocuments().stream()
				.findFirst().map(document -> UUID.fromString(document.getId())));
	}

	@Override
	public void createUser(ExternalIdentity identity, UserProfile profile) {
		String id = profile.userId().toString();
		write(tx -> {
			requireUniqueIdentifier(tx, buildIdentityQuery(identity));
			requireUniqueIdentifier(tx, users.whereEqualTo("username", profile.username()));
			if (profile.verifiedPhone().isPresent()) {
				requireUniqueIdentifier(tx, users.whereEqualTo("verifiedPhone", profile.verifiedPhone().get()));
			}
			tx.create(users.document(id), userDocumentToMapConverter.convert(new UserDocument(profile, identity)));
			return null;
		});
	}

	private void requireUniqueIdentifier(Transaction tx, Query query)
			throws ExecutionException, InterruptedException {
		if (!tx.get(query.limit(1)).get().isEmpty()) {
			throw new DuplicateRecordException("User identifier already registered");
		}
	}

	@Override
	public void updateDisplayName(UUID userId, String name) {
		try {
			users.document(userId.toString()).update("name", name).get();
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			throw new WriteFailureException("Display name update interrupted", interrupted);
		} catch (ExecutionException | RuntimeException failure) {
			if (failure instanceof NotFoundException || failure.getCause() instanceof NotFoundException) {
				throw new MissingAccountException();
			}
			throw new WriteFailureException("Display name update failed", failure);
		}
	}

	@Override
	public void updateUsername(UUID userId, String username) {
		String normalizedUsername = username.toLowerCase(Locale.ROOT);
		write(tx -> {
			DocumentSnapshot document = getUserDocumentOrThrow(tx, userId);
			if (!normalizedUsername.equals(document.getString("username"))) {
				requireUniqueIdentifier(tx, users.whereEqualTo("username", normalizedUsername));
				tx.update(document.getReference(), Map.of("username", normalizedUsername));
			}
			return null;
		});
	}

	@Override
	public Optional<String> updateProfileImage(UUID userId, Optional<String> imageKey) {
		return write(tx -> {
			DocumentSnapshot document = getUserDocumentOrThrow(tx, userId);
			Optional<String> previous = Optional.ofNullable(document.getString("imageKey"));
			if (!previous.equals(imageKey)) {
				Object value = imageKey.isPresent() ? imageKey.get() : FieldValue.delete();
				tx.update(document.getReference(), Map.of("imageKey", value));
			}
			return previous;
		});
	}

	private DocumentSnapshot getUserDocumentOrThrow(Transaction tx, UUID userId) throws ExecutionException, InterruptedException {
		DocumentSnapshot document = tx.get(users.document(userId.toString())).get();
		if (!document.exists()) {
			throw new MissingAccountException();
		}
		return document;
	}

	@Override
	public void deleteUser(UUID userId) {
		String id = userId.toString();
		write(tx -> {
			DocumentSnapshot document = tx.get(users.document(id)).get();
			if (!document.exists()) {
				return null;
			}
			QuerySnapshot devices = tx.get(firestore.collection("devices").whereEqualTo("userId", id)).get();
			QuerySnapshot groups = tx.get(firestore.collection("groups").whereArrayContains("accountIds", id)).get();

			for (QueryDocumentSnapshot device : devices) {
				tx.delete(device.getReference());
			}
			for (QueryDocumentSnapshot group : groups) {
				// Keep the participant ID, active flag and balances intact, including for former members.
				tx.update(group.getReference(),
						FieldPath.of("members", id, "name"), "Deleted User",
						FieldPath.of("members", id, "placeholder"), true,
						FieldPath.of("accountIds"), FieldValue.arrayRemove(id),
						FieldPath.of("archivedBy"), FieldValue.arrayRemove(id),
						FieldPath.of("revision"), FieldValue.increment(1));
			}
			tx.delete(document.getReference());
			return null;
		});
	}
}
