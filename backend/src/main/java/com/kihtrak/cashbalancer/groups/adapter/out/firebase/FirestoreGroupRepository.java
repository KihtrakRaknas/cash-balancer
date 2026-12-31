package com.kihtrak.cashbalancer.groups.adapter.out.firebase;

import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.FieldPath;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.kihtrak.cashbalancer.groups.adapter.out.firebase.GroupReadData.GroupFields;
import com.kihtrak.cashbalancer.groups.adapter.out.firebase.GroupReadData.MemberFields;
import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository;
import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.infrastructure.firebase.FirestoreAtomicExecutor;
import com.kihtrak.cashbalancer.infrastructure.firebase.FirestoreRepository;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
@Profile("!local")
class FirestoreGroupRepository extends FirestoreRepository implements GroupRepository {

	private final UserRepository userRepository;
	private final GroupReadDataToGroupDetailsConverter groupReadDataToGroupDetailsConverter;

	FirestoreGroupRepository(FirestoreAtomicExecutor firestoreAtomicExecutor, UserRepository userRepository,
			GroupReadDataToGroupDetailsConverter groupReadDataToGroupDetailsConverter) {
		super(firestoreAtomicExecutor);
		this.userRepository = userRepository;
		this.groupReadDataToGroupDetailsConverter = groupReadDataToGroupDetailsConverter;
	}

	@Override
	public List<GroupDetails> listGroupsForUser(UUID userId, boolean archived) {
		String id = userId.toString();
		Query memberships = firestore.collection("groups")
				.whereEqualTo(FieldPath.of("members", id, "active"), true)
				.whereEqualTo(FieldPath.of("members", id, "placeholder"), false)
				.whereEqualTo(FieldPath.of("members", id, "archived"), archived);
		Map<UUID, UserProfile> profileCache = new HashMap<>();
		List<GroupDetails> groups = new ArrayList<>();
		for (QueryDocumentSnapshot document : readQuery(memberships)) {
			groups.add(loadGroupDetails(document, profileCache));
		}
		return groups;
	}

	@Override
	public Optional<GroupDetails> getGroup(UUID groupId) {
		DocumentSnapshot document = readDocument(firestore.collection("groups").document(groupId.toString()));
		if (!document.exists()) {
			return Optional.empty();
		}
		return Optional.of(loadGroupDetails(document, new HashMap<>()));
	}

	/** Reconstructs a group from a single document and the profiles of its linked participants. */
	private GroupDetails loadGroupDetails(DocumentSnapshot document, Map<UUID, UserProfile> profileCache) {
		try {
			GroupFields group = document.toObject(GroupFields.class);
			Map<UUID, UserProfile> profiles = loadGroupMemberProfiles(group.members, profileCache);
			GroupReadData groupReadData = new GroupReadData(UUID.fromString(document.getId()), group, profiles);
			return groupReadDataToGroupDetailsConverter.convert(groupReadData);
		} catch (ReadFailureException failure) {
			throw failure;
		} catch (RuntimeException failure) {
			throw new ReadFailureException("Cannot read group " + document.getId(), failure);
		}
	}

	/**
	 * Loads current and former linked accounts, skipping placeholders.
	 *
	 * @param members membership fields keyed by participant ID
	 * @param profileCache profiles already fetched during this request
	 * @return the linked profiles belonging to this group
	 * @throws ReadFailureException if a linked profile is missing or cannot be read
	 */
	private Map<UUID, UserProfile> loadGroupMemberProfiles(Map<String, MemberFields> members,
			Map<UUID, UserProfile> profileCache) {
		Map<UUID, UserProfile> profiles = new HashMap<>();
		for (Map.Entry<String, MemberFields> entry : members.entrySet()) {
			if (entry.getValue().placeholder) {
				continue;
			}
			UUID userId = UUID.fromString(entry.getKey());
			UserProfile profile = profileCache.computeIfAbsent(userId, id -> {
				return userRepository.findById(id)
						.orElseThrow(() -> new ReadFailureException("Missing group member profile " + id));
			});
			profiles.put(userId, profile);
		}
		return Map.copyOf(profiles);
	}

	@Override
	public void createGroup(Group group) {
		throw new UnsupportedOperationException("Group creation is not implemented yet");
	}

	@Override
	public void updateGroup(Group group, long expectedRevision) {
		throw new UnsupportedOperationException("Group updates are not implemented yet");
	}

	@Override
	public void deleteGroup(UUID groupId, long expectedRevision) {
		throw new UnsupportedOperationException("Group deletion is not implemented yet");
	}
}
