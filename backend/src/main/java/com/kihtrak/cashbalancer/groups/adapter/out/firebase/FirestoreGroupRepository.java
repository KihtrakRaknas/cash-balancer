package com.kihtrak.cashbalancer.groups.adapter.out.firebase;

import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.FieldPath;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.kihtrak.cashbalancer.groups.adapter.out.firebase.GroupReadData.GroupFields;
import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository;
import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.infrastructure.firebase.FirestoreAtomicExecutor;
import com.kihtrak.cashbalancer.infrastructure.firebase.FirestoreRepository;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.StaleRevisionException;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@Profile("!local")
class FirestoreGroupRepository extends FirestoreRepository implements GroupRepository {

	private final GroupReadDataToGroupDetailsConverter groupReadDataToGroupDetailsConverter;
	private final GroupDetailsToMapConverter groupDetailsToMapConverter;

	FirestoreGroupRepository(FirestoreAtomicExecutor firestoreAtomicExecutor,
			GroupReadDataToGroupDetailsConverter groupReadDataToGroupDetailsConverter,
			GroupDetailsToMapConverter groupDetailsToMapConverter) {
		super(firestoreAtomicExecutor);
		this.groupDetailsToMapConverter = groupDetailsToMapConverter;
		this.groupReadDataToGroupDetailsConverter = groupReadDataToGroupDetailsConverter;
	}

	@Override
	public List<GroupDetails> listGroupsForUser(UUID userId, boolean archived) {
		String id = userId.toString();
		Query memberships = firestore.collection("groups")
				.whereEqualTo(FieldPath.of("members", id, "active"), true)
				.whereEqualTo(FieldPath.of("members", id, "placeholder"), false)
				.whereEqualTo(FieldPath.of("members", id, "archived"), archived);
		List<GroupDetails> groups = new ArrayList<>();
		for (QueryDocumentSnapshot document : readQuery(memberships)) {
			groups.add(loadGroupDetails(document));
		}
		return groups;
	}

	@Override
	public Optional<GroupDetails> getGroup(UUID groupId) {
		DocumentSnapshot document = readDocument(firestore.collection("groups").document(groupId.toString()));
		if (!document.exists()) {
			return Optional.empty();
		}
		return Optional.of(loadGroupDetails(document));
	}

	/** Reconstructs a group from a single document. */
	private GroupDetails loadGroupDetails(DocumentSnapshot document) {
		try {
			GroupFields group = document.toObject(GroupFields.class);
			GroupReadData groupReadData = new GroupReadData(UUID.fromString(document.getId()), group);
			return groupReadDataToGroupDetailsConverter.convert(groupReadData);
		} catch (ReadFailureException failure) {
			throw failure;
		} catch (RuntimeException failure) {
			throw new ReadFailureException("Cannot read group " + document.getId(), failure);
		}
	}

	@Override
	public void createGroup(Group group, Instant createdAt) {
		GroupDetails details = new GroupDetails(group, 1L, createdAt);
		DocumentReference document = firestore.collection("groups").document(group.groupId().toString());
		write(batch -> batch.create(document, groupDetailsToMapConverter.convert(details)));
	}

	@Override
	public void updateGroup(Group group, Instant updatedAt, long expectedRevision) {
		DocumentReference document = firestore.collection("groups").document(group.groupId().toString());
		firestoreAtomicExecutor.executeAtomically(() -> {
			DocumentSnapshot current = readDocument(document);
			if (!current.exists() || !Long.valueOf(expectedRevision).equals(current.getLong("revision"))) {
				throw new StaleRevisionException("Group", group.groupId(), expectedRevision);
			}
			GroupDetails updated = new GroupDetails(group, expectedRevision + 1, updatedAt);
			write(batch -> batch.set(document, groupDetailsToMapConverter.convert(updated)));
		});
	}

	@Override
	public void deleteGroup(UUID groupId, long expectedRevision) {
		throw new UnsupportedOperationException("Group deletion is not implemented yet");
	}
}
