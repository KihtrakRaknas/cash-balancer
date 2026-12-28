package com.kihtrak.cashbalancer.groups.application.port.out;

import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.StaleRevisionException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import org.eclipse.collections.api.map.ImmutableMap;

import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Stores groups and reads group data for a specific member. The application
 * service authorizes each operation and supplies the authenticated user's ID
 * for member-specific queries.
 *
 * <p>A group revision covers membership, settings and balances. Updates and
 * deletions check the expected revision and apply the change in one atomic
 * operation. A stale revision leaves the group unchanged.
 */
public interface GroupRepository {

	/**
	 * Group details and review status read at a single revision.
	 *
	 * @param group group state, including member balances and payment obligations
	 * @param revision version to supply when updating or deleting this group
	 * @param pendingReviewCount allocated expenses involving this user that they have
	 *                           yet to review, regardless of whether the split is resolved
	 * @param lastActivityAt time of the most recent group activity
	 */
	record GroupDetails(Group group, long revision, long pendingReviewCount, Instant lastActivityAt) {}

	/**
	 * One entry in a user's group list.
	 *
	 * @param groupId unique group identifier
	 * @param name group display name
	 * @param archived whether the requesting account has archived this group
	 * @param currency ISO 4217 currency fixed at group creation
	 * @param imageKey storage key for the optional group image
	 * @param members participants keyed by ID, including placeholders
	 * @param myBalanceMinor net balance in minor units of the group currency.
	 *                       Positive means the user is owed money, negative means they owe money
	 * @param pendingReviewCount number of allocated expenses awaiting this user's review
	 * @param lastActivityAt time of the most recent group activity
	 */
	record GroupSummary(UUID groupId, String name, boolean archived, Currency currency, Optional<String> imageKey,
			ImmutableMap<UUID, Group.Member> members, long myBalanceMinor, long pendingReviewCount,
			Instant lastActivityAt) {}

	/**
	 * Lists groups where the user has an active account membership.
	 * Archiving affects only that user's list and preserves membership.
	 *
	 * @param userId account whose memberships, balances and reviews to query
	 * @param archived {@code true} for archived groups only, {@code false} for unarchived groups only
	 * @return a list of matching {@link GroupSummary} entries, or an empty list if none match
	 * @throws ReadFailureException if the repository cannot load the group summaries
	 */
	List<GroupSummary> listGroupsForUser(UUID userId, boolean archived) throws ReadFailureException;

	/**
	 * Loads one group for an active account member, even if they archived it.
	 *
	 * @param groupId group to retrieve
	 * @param userId account whose membership and pending reviews to query
	 * @return an optional {@link GroupDetails}, empty for missing groups or inactive membership
	 * @throws ReadFailureException if the repository cannot load the group details
	 */
	Optional<GroupDetails> findGroupForUser(UUID groupId, UUID userId) throws ReadFailureException;

	/**
	 * Creates a group at its initial revision. An existing group with the
	 * same ID remains unchanged.
	 *
	 * @param group initial group state including the creator's membership
	 * @throws DuplicateRecordException if a group with this ID already exists
	 * @throws WriteFailureException if the repository cannot commit the group
	 */
	void createGroup(Group group) throws DuplicateRecordException, WriteFailureException;

	/**
	 * Saves the replacement state and advances the revision. Rejects the write
	 * if the group no longer exists or its revision has changed.
	 *
	 * @param group updated state with the original group ID and currency
	 * @param expectedRevision revision of the group details used to prepare the update
	 * @throws StaleRevisionException if the stored revision differs from
	 *         {@code expectedRevision} or the group has since been deleted
	 * @throws WriteFailureException if the repository cannot commit the group update
	 */
	void updateGroup(Group group, long expectedRevision) throws StaleRevisionException, WriteFailureException;

	/**
	 * Deletes the group when its last account member leaves. A concurrent
	 * change, such as another member joining, invalidates the deletion.
	 *
	 * @param groupId group to delete
	 * @param expectedRevision revision at which the service evaluated the last member's departure
	 * @throws StaleRevisionException if the stored revision differs from
	 *         {@code expectedRevision} or the group has since been deleted
	 * @throws WriteFailureException if the repository cannot commit the group deletion
	 */
	void deleteGroup(UUID groupId, long expectedRevision) throws StaleRevisionException, WriteFailureException;
}
