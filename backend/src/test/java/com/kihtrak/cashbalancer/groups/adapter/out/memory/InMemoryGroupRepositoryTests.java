package com.kihtrak.cashbalancer.groups.adapter.out.memory;

import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository.GroupDetails;
import com.kihtrak.cashbalancer.groups.domain.Group;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Maps;
import org.eclipse.collections.api.factory.Sets;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Currency;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class InMemoryGroupRepositoryTests {

	private static final UUID USER_ID = UUID.randomUUID();
	private static final UUID OTHER_ID = UUID.randomUUID();
	private static final UUID GROUP_ID = UUID.randomUUID();
	private static final Group.Member ACTIVE = new Group.Member("Alice", false, true, Optional.empty());
	private static final Group.Member FORMER = new Group.Member("Bob", false, false, Optional.empty());
	private static final Group GROUP = new Group(GROUP_ID, "Trip", Optional.empty(), Currency.getInstance("USD"),
			true, Optional.empty(), Maps.immutable.of(USER_ID, ACTIVE, OTHER_ID, FORMER), Sets.immutable.of(USER_ID),
			new Group.Balances(Maps.immutable.empty(), Lists.immutable.empty()));
	private static final GroupDetails ARCHIVED_GROUP = new GroupDetails(GROUP, 1, Instant.EPOCH);

	@InjectMocks private InMemoryGroupRepository inMemoryGroupRepository;

	/** Only the active account can see its archived group, including its former participant. */
	@Test
	void filtersByMembershipAndArchiveStatus() {
		inMemoryGroupRepository.groups.put(GROUP_ID, ARCHIVED_GROUP);

		assertThat(inMemoryGroupRepository.listGroupsForUser(USER_ID, true)).containsExactly(ARCHIVED_GROUP);
		assertThat(inMemoryGroupRepository.listGroupsForUser(USER_ID, false)).isEmpty();
		assertThat(inMemoryGroupRepository.listGroupsForUser(OTHER_ID, false)).isEmpty();
	}

	@Nested
	class GetGroup {

		/** A direct lookup returns the stored group even when archived. */
		@Test
		void returnsArchivedGroup() {
			inMemoryGroupRepository.groups.put(GROUP_ID, ARCHIVED_GROUP);
			assertThat(inMemoryGroupRepository.getGroup(GROUP_ID)).contains(ARCHIVED_GROUP);
		}

		/** Unknown group IDs have no result. */
		@Test
		void returnsEmptyForMissingGroup() {
			assertThat(inMemoryGroupRepository.getGroup(GROUP_ID)).isEmpty();
		}
	}
}
