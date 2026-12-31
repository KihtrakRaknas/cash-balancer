package com.kihtrak.cashbalancer.groups.application;

import com.kihtrak.cashbalancer.activity.application.port.out.ActivityRepository;
import com.kihtrak.cashbalancer.activity.domain.Activity;
import com.kihtrak.cashbalancer.activity.domain.ActivityMetadata;
import com.kihtrak.cashbalancer.activity.domain.Change;
import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository;
import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository.GroupDetails;
import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import com.kihtrak.cashbalancer.shared.application.exception.ForbiddenException;
import com.kihtrak.cashbalancer.shared.application.exception.RecordNotFoundException;
import com.kihtrak.cashbalancer.shared.application.port.out.AtomicExecutor;
import com.kihtrak.cashbalancer.shared.application.port.out.ImageStorage;
import com.kihtrak.cashbalancer.transactions.application.port.out.TransactionRepository;
import org.eclipse.collections.impl.factory.Lists;
import org.eclipse.collections.impl.factory.Maps;
import org.eclipse.collections.impl.factory.Sets;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.net.URI;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupServiceTests {

	private static final UUID GROUP_ID = UUID.fromString("c98319db-72ba-4b18-bb8b-27269ee42c4c");
	private static final UUID ACTOR_ID = UUID.fromString("a68a51b4-b2b0-4873-b8c0-795637457f84");
	private static final ActivityMetadata METADATA = new ActivityMetadata(
			UUID.fromString("0c506532-fe4b-4090-af72-bd3498f4292e"), ACTOR_ID, Instant.EPOCH);
	private static final Group GROUP = new Group(GROUP_ID, "Trip", Optional.empty(), Currency.getInstance("USD"),
			true, Optional.empty(), Maps.immutable.of(ACTOR_ID, new Group.Member("Alice", false, true, Optional.empty())),
			Sets.immutable.empty(), new Group.Balances(Maps.immutable.of(ACTOR_ID, 0L), Lists.immutable.empty()));
	private static final long REVISION = 2L;
	private static final Activity.GroupChanges CHANGES = new Activity.GroupChanges(
			Optional.of(new Change<>(Optional.of("Travel"), Optional.of(GROUP.name()))),
			Optional.empty(), Optional.empty());

	private static final Group.Member MEMBER = new Group.Member("Alice", false, true, Optional.of("avatar"));
	private static final UUID OTHER_ID = UUID.randomUUID();
	private static final Group TRIP = new Group(GROUP_ID, "Trip", Optional.empty(), Currency.getInstance("USD"),
			true, Optional.of("photo"), Maps.immutable.of(ACTOR_ID, MEMBER), Sets.immutable.empty(),
			new Group.Balances(Maps.immutable.of(ACTOR_ID, -42L, OTHER_ID, 42L), Lists.immutable.empty()));
	private static final Group HOME = new Group(UUID.randomUUID(), "Home", Optional.empty(), Currency.getInstance("USD"),
			true, Optional.empty(), Maps.immutable.of(ACTOR_ID, MEMBER), Sets.immutable.empty(),
			new Group.Balances(Maps.immutable.empty(), Lists.immutable.empty()));
	private static final List<GroupDetails> GROUPS = List.of(
			new GroupDetails(TRIP, REVISION, Instant.EPOCH), new GroupDetails(HOME, REVISION, Instant.EPOCH));
	private static final ImageDownload AVATAR = new ImageDownload(URI.create("https://example.com/avatar"),
			OffsetDateTime.parse("2026-01-01T00:00Z"));
	private static final ImageDownload PHOTO = new ImageDownload(URI.create("https://example.com/photo"), AVATAR.expiresAt());

	@Mock
	private AtomicExecutor atomicExecutor;

	@Mock
	private GroupRepository groupRepository;

	@Mock
	private ActivityRepository activityRepository;

	@Mock
	private TransactionRepository transactionRepository;

	@Mock
	private ImageStorage imageStorage;

	@InjectMocks
	private GroupService groupService;

	@Nested
	class GetGroup {

		/** Combines the member's summary with balances and payment suggestions. */
		@Test
		void returnsMemberOverview() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(GROUPS.getFirst()));
			when(imageStorage.generateDownloadUrl("avatar")).thenReturn(AVATAR);
			when(imageStorage.generateDownloadUrl("photo")).thenReturn(PHOTO);
			when(transactionRepository.countPendingReviews(GROUP_ID, ACTOR_ID)).thenReturn(2L);

			GroupOverview overview = groupService.getGroup(GROUP_ID, ACTOR_ID);

			assertThat(overview.summary().myBalanceMinor()).isEqualTo(-42);
			assertThat(overview.summary().pendingReviewCount()).isEqualTo(2);
			assertThat(overview.summary().image()).contains(PHOTO);
			assertThat(overview.balances()).isEqualTo(TRIP.balances().netMinor());
			assertThat(overview.paymentObligations()).containsExactly(new Group.Obligation(ACTOR_ID, OTHER_ID, 42));
		}

		/** A missing group is distinguishable from an existing group with restricted access. */
		@Test
		void rejectsMissingGroup() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.empty());

			assertThatThrownBy(() -> groupService.getGroup(GROUP_ID, ACTOR_ID))
					.isInstanceOf(RecordNotFoundException.class);
		}

		/** Nonmembers cannot trigger review queries or obtain signed image links. */
		@Test
		void rejectsNonmember() {
			when(groupRepository.getGroup(GROUP_ID)).thenReturn(Optional.of(GROUPS.getFirst()));

			assertThatThrownBy(() -> groupService.getGroup(GROUP_ID, OTHER_ID))
					.isInstanceOf(ForbiddenException.class);
			verifyNoInteractions(imageStorage, transactionRepository);
		}
	}

	@Nested
	class ListGroups {

		/** Only the requesting member's balance is listed, defaulting to zero when absent. */
		@Test
		void selectsMemberBalance() {
			when(groupRepository.listGroupsForUser(ACTOR_ID, false)).thenReturn(GROUPS);

			List<GroupSummaryItem> groups = groupService.listGroups(ACTOR_ID, false);

			assertThat(groups).extracting(GroupSummaryItem::myBalanceMinor).containsExactly(-42L, 0L);
		}

		/** A group archived by the requesting member retains its activity time. */
		@Test
		void listsArchivedGroup() {
			Group archived = new Group(GROUP_ID, GROUP.name(), GROUP.description(), GROUP.currency(),
					GROUP.simplifyPayments(), GROUP.imageKey(), GROUP.members(), Sets.immutable.of(ACTOR_ID), GROUP.balances());
			when(groupRepository.listGroupsForUser(ACTOR_ID, true))
					.thenReturn(List.of(new GroupDetails(archived, REVISION, Instant.EPOCH)));

			GroupSummaryItem listed = groupService.listGroups(ACTOR_ID, true).getFirst();

			assertThat(listed.archived()).isTrue();
			assertThat(listed.lastActivityAt()).isEqualTo(Instant.EPOCH);
		}

		/** Each group receives the review count for the requesting user. */
		@Test
		void includesPendingReviewsPerGroup() {
			when(groupRepository.listGroupsForUser(ACTOR_ID, false)).thenReturn(GROUPS);
			when(transactionRepository.countPendingReviews(TRIP.groupId(), ACTOR_ID)).thenReturn(2L);
			when(transactionRepository.countPendingReviews(HOME.groupId(), ACTOR_ID)).thenReturn(1L);

			List<GroupSummaryItem> groups = groupService.listGroups(ACTOR_ID, false);

			assertThat(groups).extracting(GroupSummaryItem::pendingReviewCount).containsExactly(2L, 1L);
		}

		/** Each image gets one download link even when a participant appears in multiple groups. */
		@Test
		void signsEachImageOnce() {
			when(groupRepository.listGroupsForUser(ACTOR_ID, false)).thenReturn(GROUPS);
			when(imageStorage.generateDownloadUrl("avatar")).thenReturn(AVATAR);
			when(imageStorage.generateDownloadUrl("photo")).thenReturn(PHOTO);

			List<GroupSummaryItem> groups = groupService.listGroups(ACTOR_ID, false);

			assertThat(groups.getFirst().image()).contains(PHOTO);
			assertThat(groups.getLast().image()).isEmpty();
			assertThat(groups).allSatisfy(group -> assertThat(group.members().getFirst().image()).contains(AVATAR));
			verify(imageStorage).generateDownloadUrl("avatar");
		}
	}

	/** Both creation writes are deferred until the executor runs the callback. */
	@Test
	void createGroupCommitsWithActivity() {
		ArgumentCaptor<Runnable> operation = ArgumentCaptor.forClass(Runnable.class);

		groupService.createGroup(GROUP, METADATA);

		verifyNoInteractions(groupRepository, activityRepository);
		verify(atomicExecutor).executeAtomically(operation.capture());
		operation.getValue().run();
		verify(groupRepository).createGroup(GROUP);
		verify(activityRepository).createActivity(GROUP_ID, new Activity.GroupCreated(METADATA, GROUP_ID, GROUP.name()));
	}

	/** Both update writes share the operation that checks the expected revision. */
	@Test
	void updateGroupCommitsWithActivity() {
		ArgumentCaptor<Runnable> operation = ArgumentCaptor.forClass(Runnable.class);

		groupService.updateGroup(GROUP, REVISION, CHANGES, METADATA);

		verifyNoInteractions(groupRepository, activityRepository);
		verify(atomicExecutor).executeAtomically(operation.capture());
		operation.getValue().run();
		verify(groupRepository).updateGroup(GROUP, REVISION);
		verify(activityRepository).createActivity(GROUP_ID, new Activity.GroupUpdated(METADATA, GROUP_ID, CHANGES));
	}
}
