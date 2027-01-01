package com.kihtrak.cashbalancer.groups.adapter.out.memory;

import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository.GroupDetails;
import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.StaleRevisionException;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Maps;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class InMemoryGroupRepositoryTests {

	private static final UUID USER_ID = UUID.randomUUID();
	private static final UUID OTHER_ID = UUID.randomUUID();
	private static final UUID GROUP_ID = UUID.randomUUID();
	private static final Group.Member ACTIVE = Group.Member.builder()
			.active(true)
			.archived(true)
			.placeholderName(Optional.empty())
			.build();
	private static final Group.Member FORMER = Group.Member.builder()
			.active(false)
			.placeholderName(Optional.empty())
			.build();
	private static final Group GROUP = new Group(GROUP_ID, "Trip", Optional.empty(), Currency.getInstance("USD"),
			true, Optional.empty(), Maps.immutable.of(USER_ID, ACTIVE, OTHER_ID, FORMER),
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
	class CreateGroup {

		/** Starts at revision 1 with the supplied creation timestamp. */
		@Test
		void storesGroupDetails() {
			inMemoryGroupRepository.createGroup(GROUP, Instant.EPOCH);
			assertThat(inMemoryGroupRepository.groups.get(GROUP_ID)).isEqualTo(ARCHIVED_GROUP);
		}

		/** Creating an existing group leaves the original state untouched. */
		@Test
		void rejectsDuplicate() {
			inMemoryGroupRepository.createGroup(GROUP, Instant.EPOCH);

			assertThatThrownBy(() -> inMemoryGroupRepository.createGroup(GROUP, Instant.EPOCH.plusSeconds(1)))
					.isInstanceOf(DuplicateRecordException.class);
			assertThat(inMemoryGroupRepository.groups.get(GROUP_ID)).isEqualTo(ARCHIVED_GROUP);
		}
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

	@Nested
	class UpdateGroup {
		/** A successful update advances the revision and activity time. */
		@Test
		void advancesRevision() {
			inMemoryGroupRepository.groups.put(GROUP_ID, ARCHIVED_GROUP);
			Group updated = GROUP.toBuilder().name("Travel").build();
			inMemoryGroupRepository.updateGroup(updated, Instant.EPOCH.plusSeconds(1), 1L);
			assertThat(inMemoryGroupRepository.groups.get(GROUP_ID))
					.isEqualTo(new GroupDetails(updated, 2L, Instant.EPOCH.plusSeconds(1)));
		}

		/** A stale update cannot overwrite the current revision. */
		@Test
		void rejectsStaleRevision() {
			inMemoryGroupRepository.groups.put(GROUP_ID, ARCHIVED_GROUP);
			assertThatThrownBy(() -> inMemoryGroupRepository.updateGroup(GROUP, Instant.EPOCH, 0L))
					.isInstanceOf(StaleRevisionException.class);
		}
	}
}
