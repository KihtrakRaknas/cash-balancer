package com.kihtrak.cashbalancer.groups.adapter.out.memory;

import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository;
import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.infrastructure.memory.InMemoryRepository;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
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
	public void updateGroup(Group group, long expectedRevision) {
		throw new UnsupportedOperationException("Group updates are not implemented yet");
	}

	@Override
	public void deleteGroup(UUID groupId, long expectedRevision) {
		throw new UnsupportedOperationException("Group deletion is not implemented yet");
	}
}
