package com.kihtrak.cashbalancer.groups.adapter.out.memory;

import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository;
import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.infrastructure.memory.InMemoryRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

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
			Group.Member member = group.members().get(userId);
			return member != null && member.active() && !member.placeholder()
					&& group.archivedBy().contains(userId) == archived;
		}).toList();
	}

	@Override
	public Optional<GroupDetails> findGroupForUser(UUID groupId, UUID userId) {
		throw new UnsupportedOperationException("Group details are not implemented yet");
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
