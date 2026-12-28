package com.kihtrak.cashbalancer.users.adapter.out.firebase;

import com.google.api.gax.rpc.NotFoundException;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.QuerySnapshot;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.FieldPath;
import com.google.cloud.firestore.FieldValue;
import com.kihtrak.cashbalancer.infrastructure.firebase.FirestoreAtomicExecutor;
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

/** Checks indexed user fields inside the transaction that creates or updates a profile. */
@Repository
@Profile("!local")
class FirestoreUserRepository extends FirestoreRepository implements UserRepository {

	private final CollectionReference users;
	private final DocumentSnapshotToUserProfileConverter documentSnapshotToUserProfileConverter;
	private final UserDocumentToMapConverter userDocumentToMapConverter;

	FirestoreUserRepository(FirestoreAtomicExecutor firestoreAtomicExecutor,
			DocumentSnapshotToUserProfileConverter documentSnapshotToUserProfileConverter,
			UserDocumentToMapConverter userDocumentToMapConverter) {
		super(firestoreAtomicExecutor);
		this.documentSnapshotToUserProfileConverter = documentSnapshotToUserProfileConverter;
		this.userDocumentToMapConverter = userDocumentToMapConverter;
		users = firestore.collection("users");
	}

	@Override
	public Optional<UserProfile> findById(UUID userId) {
		DocumentSnapshot document = readDocument(users.document(userId.toString()));
		if (!document.exists()) {
			return Optional.empty();
		}
		return Optional.of(documentSnapshotToUserProfileConverter.convert(document));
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
		QuerySnapshot matches = readQuery(query.limit(1));
		return matches.getDocuments().stream()
				.findFirst()
				.map(document -> UserDocument.parseUserId(document.getId()));
	}

	@Override
	public void createUser(ExternalIdentity identity, UserProfile profile) {
		String id = profile.userId().toString();
		firestoreAtomicExecutor.executeAtomically(() -> {
			requireUniqueIdentifier(buildIdentityQuery(identity));
			requireUniqueIdentifier(users.whereEqualTo("username", profile.username()));
			if (profile.verifiedPhone().isPresent()) {
				requireUniqueIdentifier(users.whereEqualTo("verifiedPhone", profile.verifiedPhone().get()));
			}
			Map<String, Object> fields = userDocumentToMapConverter.convert(new UserDocument(profile, identity));
			write(writer -> writer.create(users.document(id), fields));
		});
	}

	private void requireUniqueIdentifier(Query query) {
		if (!readQuery(query.limit(1)).isEmpty()) {
			throw new DuplicateRecordException("User identifier already registered");
		}
	}

	@Override
	public void updateDisplayName(UUID userId, String name) {
		DocumentReference user = users.document(userId.toString());
		try {
			write(writer -> writer.update(user, Map.of("name", name)));
		} catch (WriteFailureException failure) {
			for (Throwable cause = failure.getCause(); cause != null; cause = cause.getCause()) {
				if (cause instanceof NotFoundException) {
					throw new MissingAccountException();
				}
			}
			throw failure;
		}
	}

	@Override
	public void updateUsername(UUID userId, String username) {
		String normalizedUsername = username.toLowerCase(Locale.ROOT);
		firestoreAtomicExecutor.executeAtomically(() -> {
			DocumentSnapshot document = getUserDocumentOrThrow(userId);
			if (!normalizedUsername.equals(document.getString("username"))) {
				requireUniqueIdentifier(users.whereEqualTo("username", normalizedUsername));
				write(writer -> writer.update(document.getReference(), Map.of("username", normalizedUsername)));
			}
		});
	}

	@Override
	public Optional<String> updateProfileImage(UUID userId, Optional<String> imageKey) {
		return firestoreAtomicExecutor.executeAtomically(() -> {
			DocumentSnapshot document = getUserDocumentOrThrow(userId);
			Optional<String> previous = Optional.ofNullable(document.getString("imageKey"));
			if (!previous.equals(imageKey)) {
				Object value = imageKey.isPresent() ? imageKey.get() : FieldValue.delete();
				write(writer -> writer.update(document.getReference(), Map.of("imageKey", value)));
			}
			return previous;
		});
	}

	private DocumentSnapshot getUserDocumentOrThrow(UUID userId) {
		DocumentSnapshot document = readDocument(users.document(userId.toString()));
		if (!document.exists()) {
			throw new MissingAccountException();
		}
		return document;
	}

	@Override
	public void deleteUser(UUID userId) {
		String id = userId.toString();
		firestoreAtomicExecutor.executeAtomically(() -> {
			DocumentSnapshot document = readDocument(users.document(id));
			if (!document.exists()) {
				return;
			}
			QuerySnapshot devices = readQuery(firestore.collection("devices").whereEqualTo("userId", id));
			QuerySnapshot groups = readQuery(firestore.collection("groups").whereArrayContains("accountIds", id));

			write(writer -> {
				for (QueryDocumentSnapshot device : devices) {
					writer.delete(device.getReference());
				}
				for (QueryDocumentSnapshot group : groups) {
					// Keep the participant ID, active flag and balances intact, including for former members.
					writer.update(group.getReference(),
							FieldPath.of("members", id, "name"), "Deleted User",
							FieldPath.of("members", id, "placeholder"), true,
							FieldPath.of("accountIds"), FieldValue.arrayRemove(id),
							FieldPath.of("archivedBy"), FieldValue.arrayRemove(id),
							FieldPath.of("revision"), FieldValue.increment(1));
				}
				writer.delete(document.getReference());
			});
		});
	}
}
