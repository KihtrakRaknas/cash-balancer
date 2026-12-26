package com.kihtrak.cashbalancer.groups.application.port.out;

import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.StaleRevisionException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Stores group invitations for placeholder participants. Each placeholder
 * can have one active invitation at a time. Acceptance grants full membership,
 * even when the invitation opens a specific transaction.
 *
 * <p>An invitation is active until it expires, is revoked or is consumed.
 * Acceptance and rejection each check that the expected invitation is still
 * active and unchanged, then consume it in the same atomic operation.
 */
public interface InvitationRepository {

	/**
	 * Defines who can accept or reject an invitation and what proof they need.
	 */
	sealed interface RedemptionPolicy {
		/**
		 * An invitation addressed by username remains bound to the same account after a rename.
		 *
		 * @param userId immutable account ID resolved when the invitation was issued
		 */
		record Account(UUID userId) implements RedemptionPolicy {}
		/**
		 * An invitation for the verified owner of a phone number.
		 *
		 * @param number destination phone number in E.164 format
		 */
		record Phone(String number) implements RedemptionPolicy {}
		/**
		 * An untargeted invitation. The invitation ID alone grants no access.
		 *
		 * @param tokenDigest digest used to verify the secret supplied with the share link
		 */
		record Link(String tokenDigest) implements RedemptionPolicy {}
	}

	/**
	 * An invitation to take over an existing placeholder's participation in a group.
	 *
	 * @param invitationId unique identifier for this invitation
	 * @param groupId group offering membership
	 * @param participantId placeholder whose assignments and balance transfer on acceptance
	 * @param invitedBy account that issued the invitation
	 * @param redemptionPolicy identity or proof required to respond
	 * @param transactionId optional transaction in the group to open after acceptance
	 * @param expiresAt instant at which the invitation stops accepting responses
	 */
	record Invitation(UUID invitationId, UUID groupId, UUID participantId, UUID invitedBy,
			RedemptionPolicy redemptionPolicy, Optional<UUID> transactionId, Instant expiresAt) {}

	/**
	 * Invitation details for the recipient's pending list.
	 *
	 * @param invitation active invitation addressed to the recipient
	 * @param groupName display name of the group
	 * @param inviter group member who issued the invitation
	 */
	record Pending(Invitation invitation, String groupName, Group.Member inviter) {}

	/**
	 * Lists invitations addressed to the account or its verified phone number.
	 * Untargeted links are excluded.
	 *
	 * @param userId recipient account ID
	 * @return pending invitations with group and inviter details, or an empty list
	 * @throws ReadFailureException if the repository cannot load the pending invitations
	 */
	List<Pending> findPendingFor(UUID userId) throws ReadFailureException;

	/**
	 * Finds an active invitation by its unique ID.
	 *
	 * @param invitationId invitation to look up
	 * @return the active invitation, or empty if missing, expired, revoked or consumed
	 * @throws ReadFailureException if the repository cannot load the invitation
	 */
	Optional<Invitation> findActiveInvitationById(UUID invitationId) throws ReadFailureException;

	/**
	 * Creates an invitation or returns the active one for the same redemption policy and
	 * transaction. Conflicting parameters leave the existing invitation unchanged
	 * and result in a conflict.
	 *
	 * @param invitation proposed invitation for the placeholder
	 * @return the newly issued or matching active invitation
	 * @throws InvitationConflictException if the placeholder has a different active invitation
	 * @throws WriteFailureException if the repository cannot commit the invitation
	 */
	Invitation issueInvitation(Invitation invitation)
			throws InvitationConflictException, WriteFailureException;

	/**
	 * Invalidates the active invitation while preserving the placeholder and its history.
	 *
	 * @param groupId group containing the placeholder
	 * @param participantId placeholder whose invitation is revoked
	 * @throws WriteFailureException if the repository cannot commit the revocation
	 */
	void revokeInvitation(UUID groupId, UUID participantId) throws WriteFailureException;

	/**
	 * Atomically replaces the placeholder with the accepting account in membership
	 * and transactions, preserving balances and historical attribution. For an existing
	 * member, a transaction involving both identities prevents the merge, including
	 * when either identity is a payer or settlement party.
	 *
	 * @param expected invitation state expected at the time of the write
	 * @param userId account accepting membership
	 * @throws StaleRevisionException if the expected invitation is no longer active or has changed
	 * @throws InvitationConflictException if both identities appear in the same transaction
	 * @throws WriteFailureException if the repository cannot commit the acceptance
	 */
	void accept(Invitation expected, UUID userId)
			throws StaleRevisionException, InvitationConflictException, WriteFailureException;

	/**
	 * Consumes the invitation without changing the placeholder, assignments or balances.
	 *
	 * @param expected invitation state expected at the time of the write
	 * @throws StaleRevisionException if the expected invitation is no longer active or has changed
	 * @throws WriteFailureException if the repository cannot commit the rejection
	 */
	void reject(Invitation expected) throws StaleRevisionException, WriteFailureException;
}
