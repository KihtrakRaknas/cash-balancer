package com.kihtrak.cashbalancer.groups.application;

import com.kihtrak.cashbalancer.activity.application.port.out.ActivityRepository;
import com.kihtrak.cashbalancer.activity.domain.Activity;
import com.kihtrak.cashbalancer.activity.domain.ActivityMetadata;
import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository;
import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.StaleRevisionException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.shared.application.port.out.AtomicExecutor;

/** Commits group changes and their corresponding activity entries together. */
public class GroupService {

	private final AtomicExecutor atomicExecutor;
	private final GroupRepository groupRepository;
	private final ActivityRepository activityRepository;

	public GroupService(AtomicExecutor atomicExecutor, GroupRepository groupRepository,
			ActivityRepository activityRepository) {
		this.atomicExecutor = atomicExecutor;
		this.groupRepository = groupRepository;
		this.activityRepository = activityRepository;
	}

	/**
	 * Creates a group and records its initial name in the group's history.
	 *
	 * @param group initial state including the creator's membership
	 * @param metadata activity ID, creator and time shared across retries
	 * @throws DuplicateRecordException if the group or activity ID already exists
	 * @throws WriteFailureException if the commit cannot be confirmed
	 */
	public void createGroup(Group group, ActivityMetadata metadata) {
		Activity.GroupCreated activity = new Activity.GroupCreated(metadata, group.groupId(), group.name());
		atomicExecutor.executeAtomically(() -> {
			groupRepository.createGroup(group);
			activityRepository.createActivity(group.groupId(), activity);
		});
	}

	/**
	 * Saves group details and their history entry at the expected revision.
	 *
	 * @param group updated group state
	 * @param expectedRevision revision used to prepare the changes
	 * @param changes group details that changed
	 * @param metadata activity ID, actor and time shared across retries
	 * @throws StaleRevisionException if the group changed or was deleted
	 * @throws DuplicateRecordException if the activity ID already exists
	 * @throws WriteFailureException if the commit cannot be confirmed
	 */
	public void updateGroup(Group group, long expectedRevision, Activity.GroupChanges changes,
			ActivityMetadata metadata) {
		Activity.GroupUpdated activity = new Activity.GroupUpdated(metadata, group.groupId(), changes);
		atomicExecutor.executeAtomically(() -> {
			groupRepository.updateGroup(group, expectedRevision);
			activityRepository.createActivity(group.groupId(), activity);
		});
	}
}
