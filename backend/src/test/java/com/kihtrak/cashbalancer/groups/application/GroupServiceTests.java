package com.kihtrak.cashbalancer.groups.application;

import com.kihtrak.cashbalancer.activity.application.port.out.ActivityRepository;
import com.kihtrak.cashbalancer.activity.domain.Activity;
import com.kihtrak.cashbalancer.activity.domain.ActivityMetadata;
import com.kihtrak.cashbalancer.activity.domain.Change;
import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository;
import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.shared.application.port.out.AtomicExecutor;
import org.eclipse.collections.impl.factory.Lists;
import org.eclipse.collections.impl.factory.Maps;
import org.eclipse.collections.impl.factory.Sets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Currency;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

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

	@Mock
	private AtomicExecutor atomicExecutor;

	@Mock
	private GroupRepository groupRepository;

	@Mock
	private ActivityRepository activityRepository;

	@InjectMocks
	private GroupService groupService;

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
