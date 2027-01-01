package com.kihtrak.cashbalancer.groups.adapter.out.memory;

import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository;
import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.infrastructure.memory.InMemoryRepository;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.StaleRevisionException;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
@Profile("local")
class InMemoryGroupRepository extends InMemoryRepository implements GroupRepository {

	final Map<UUID, GroupDetails> groups = createMap();

	@Override
	public synchronized List<GroupDetails> listGroupsForUser(UUID userId, boolean archived) {
		return groups.values().stream().filter(entry -> {
			Group group = entry.group();
			return group.isActiveMember(userId)
					&& group.members().get(userId).archived() == archived;
		}).toList();
	}

	@Override
	public synchronized Optional<GroupDetails> getGroup(UUID groupId) {
		return Optional.ofNullable(groups.get(groupId));
	}

	@Override
	public synchronized void createGroup(Group group, Instant createdAt) {
		GroupDetails details = new GroupDetails(group, 1L, createdAt);
		if (groups.putIfAbsent(group.groupId(), details) != null) {
			throw new DuplicateRecordException("Group already exists");
		}
	}

	@Override
	public synchronized void updateGroup(Group group, Instant updatedAt, long expectedRevision) {
		GroupDetails current = groups.get(group.groupId());
		if (current == null || current.revision() != expectedRevision) {
			throw new StaleRevisionException("Group", group.groupId(), expectedRevision);
		}
		groups.put(group.groupId(), new GroupDetails(group, expectedRevision + 1, updatedAt));
	}

	@Override
	public void deleteGroup(UUID groupId, long expectedRevision) {
		throw new UnsupportedOperationException("Group deletion is not implemented yet");
	}
}
