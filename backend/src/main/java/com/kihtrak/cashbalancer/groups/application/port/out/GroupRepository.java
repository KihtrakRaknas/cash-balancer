package com.kihtrak.cashbalancer.groups.application.port.out;

import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.StaleRevisionException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Stores groups and queries memberships. The application
 * service authorizes each operation and supplies the authenticated user's ID
 * for member-specific queries.
 *
 * <p>A group revision covers membership, settings and balances. Updates and
 * deletions check the expected revision and apply the change in one atomic
 * operation. A stale revision leaves the group unchanged.
 */
public interface GroupRepository {

	/**
	 * Group details read at a single revision.
	 *
	 * @param group group state, including member balances and payment obligations
	 * @param revision version to supply when updating or deleting this group
	 * @param lastActivityAt time of the most recent group activity
	 */
	record GroupDetails(Group group, long revision, Instant lastActivityAt) {}

	/**
	 * Lists groups where the user has an active account membership.
	 * Archiving affects only that user's list and preserves membership.
	 *
	 * @param userId account whose memberships and balances to query
	 * @param archived {@code true} for archived groups only, {@code false} for unarchived groups only
	 * @return a list of matching {@link GroupDetails} entries, or an empty list if none match
	 * @throws ReadFailureException if the repository cannot load the groups
	 */
	List<GroupDetails> listGroupsForUser(UUID userId, boolean archived) throws ReadFailureException;

	/**
	 * Loads a group independently of the requesting account.
	 *
	 * @param groupId group to retrieve
	 * @return the group details, or empty if the group does not exist
	 * @throws ReadFailureException if the repository cannot load the group details
	 */
	Optional<GroupDetails> getGroup(UUID groupId) throws ReadFailureException;

	/**
	 * Creates a group at revision 1. An existing group with the
	 * same ID remains unchanged.
	 *
	 * @param group initial group state including the creator's membership
	 * @param createdAt creation activity timestamp, stored as the group's last activity time
	 * @throws DuplicateRecordException if a group with this ID already exists
	 * @throws WriteFailureException if the repository cannot commit the group
	 */
	void createGroup(Group group, Instant createdAt) throws DuplicateRecordException, WriteFailureException;

	/**
	 * Saves the replacement state and advances the revision. Rejects the write
	 * if the group no longer exists or its revision has changed.
	 *
	 * @param group updated state with the original group ID and currency
	 * @param updatedAt timestamp of the activity committed with this update
	 * @param expectedRevision revision of the group details used to prepare the update
	 * @throws ReadFailureException if the stored revision cannot be read
	 * @throws StaleRevisionException if the stored revision differs from
	 *         {@code expectedRevision} or the group has since been deleted
	 * @throws WriteFailureException if the repository cannot commit the group update
	 */
	void updateGroup(Group group, Instant updatedAt, long expectedRevision)
			throws ReadFailureException, StaleRevisionException, WriteFailureException;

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
