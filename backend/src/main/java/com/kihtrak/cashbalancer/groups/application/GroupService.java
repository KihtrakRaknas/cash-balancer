package com.kihtrak.cashbalancer.groups.application;

import com.kihtrak.cashbalancer.activity.application.port.out.ActivityRepository;
import com.kihtrak.cashbalancer.activity.domain.Activity;
import com.kihtrak.cashbalancer.activity.domain.ActivityMetadata;
import com.kihtrak.cashbalancer.groups.application.GroupSummaryItem.MemberSummary;
import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository;
import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository.GroupDetails;
import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.ForbiddenException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.RecordNotFoundException;
import com.kihtrak.cashbalancer.shared.application.exception.StaleRevisionException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.shared.application.port.out.AtomicExecutor;
import com.kihtrak.cashbalancer.shared.application.port.out.ImageStorage;
import com.kihtrak.cashbalancer.transactions.application.port.out.TransactionRepository;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.impl.factory.Lists;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Lists groups for a member and commits group changes with their activity entries. */
@Service
public class GroupService {

	private final AtomicExecutor atomicExecutor;
	private final GroupRepository groupRepository;
	private final ActivityRepository activityRepository;
	private final TransactionRepository transactionRepository;
	private final ImageStorage imageStorage;

	public GroupService(AtomicExecutor atomicExecutor, GroupRepository groupRepository,
			@Lazy ActivityRepository activityRepository, TransactionRepository transactionRepository,
			ImageStorage imageStorage) {
		this.atomicExecutor = atomicExecutor;
		this.groupRepository = groupRepository;
		this.activityRepository = activityRepository;
		this.transactionRepository = transactionRepository;
		this.imageStorage = imageStorage;
	}

	/**
	 * Lists the user's groups and signs each distinct image key once per request.
	 *
	 * @param userId registered account requesting the list
	 * @param archived whether to return archived groups
	 * @return group list entries with personal balances, review counts and signed images
	 * @throws ReadFailureException if groups, reviews or image links cannot be loaded
	 */
	public List<GroupSummaryItem> listGroups(UUID userId, boolean archived) {
		List<GroupDetails> groups = groupRepository.listGroupsForUser(userId, archived);
		Map<String, ImageDownload> downloads = new HashMap<>();
		List<GroupSummaryItem> result = new ArrayList<>();
		for (GroupDetails details : groups) {
			result.add(buildGroupSummary(details, userId, downloads));
		}
		return List.copyOf(result);
	}

	/**
	 * Retrieves the group with payment suggestions and the requesting member's summary.
	 *
	 * @param groupId group to retrieve
	 * @param userId registered account requesting access
	 * @return the group details visible to the member
	 * @throws RecordNotFoundException if the group does not exist
	 * @throws ForbiddenException if the account is not an active member
	 * @throws ReadFailureException if the group, reviews or image links cannot be loaded
	 */
	public GroupOverview getGroup(UUID groupId, UUID userId) {
		GroupDetails details = getGroupForMemberOrThrow(groupId, userId);
		Group group = details.group();
		GroupSummaryItem summary = buildGroupSummary(details, userId, new HashMap<>());
		return GroupOverview.builder()
				.summary(summary)
				.description(group.description())
				.simplifyPayments(group.simplifyPayments())
				.balances(group.balances().netMinor())
				.paymentObligations(group.paymentObligations())
				.build();
	}

	/** Authorizes membership before signing images or loading the member's pending review count. */
	private GroupDetails getGroupForMemberOrThrow(UUID groupId, UUID userId) {
		GroupDetails details = groupRepository.getGroup(groupId)
				.orElseThrow(() -> new RecordNotFoundException("Group not found"));
		if (!details.group().isActiveMember(userId)) {
			throw new ForbiddenException("Active group membership required");
		}
		return details;
	}

	/** Builds the fields shared by the group list and the individual group view. */
	private GroupSummaryItem buildGroupSummary(GroupDetails details, UUID userId, Map<String, ImageDownload> downloads) {
		Group group = details.group();
		MutableList<MemberSummary> members = Lists.mutable.empty();
		group.members().forEachKeyValue((id, member) -> {
			Optional<ImageDownload> image = getImageDownload(member.imageKey(), downloads);
			MemberSummary memberSummary = MemberSummary.builder()
					.participantId(id)
					.name(member.name())
					.placeholder(member.placeholder())
					.active(member.active())
					.image(image)
					.build();
			members.add(memberSummary);
		});

		long myBalanceMinor = group.balances().netMinor().getOrDefault(userId, 0L);
		long pendingReviewCount = transactionRepository.countPendingReviews(group.groupId(), userId);
		return GroupSummaryItem.builder()
				.groupId(group.groupId())
				.name(group.name())
				.archived(group.archivedBy().contains(userId))
				.currency(group.currency())
				.members(members.toImmutable())
				.myBalanceMinor(myBalanceMinor)
				.pendingReviewCount(pendingReviewCount)
				.lastActivityAt(details.lastActivityAt())
				.image(getImageDownload(group.imageKey(), downloads))
				.build();
	}

	/** Reuses the signed link when an image appears in more than one group. */
	private Optional<ImageDownload> getImageDownload(Optional<String> imageKey, Map<String, ImageDownload> downloads) {
		return imageKey.map(key -> downloads.computeIfAbsent(key, imageStorage::generateDownloadUrl));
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
