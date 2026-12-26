package com.kihtrak.cashbalancer.activity.domain;

import java.util.Optional;
import java.util.UUID;

/**
 * One entry in a group's append-only history. The originating write commits
 * the entry together with the change it describes. Each variant names its target.
 * Never record image URLs, contact details, credentials or other private data.
 */
public sealed interface Activity {

	/** @return the entry's identity, actor and recording time */
	ActivityMetadata metadata();

	record GroupCreated(ActivityMetadata metadata, UUID groupId, String name) implements Activity {}

	record GroupUpdated(ActivityMetadata metadata, UUID groupId, GroupChanges changes) implements Activity {}

	record GroupChanges(Optional<Change<String>> name, Optional<Change<String>> description,
			Optional<Change<Boolean>> simplifyPayments) {}

	record GroupImageUpdated(ActivityMetadata metadata, UUID groupId) implements Activity {}

	record GroupImageRemoved(ActivityMetadata metadata, UUID groupId) implements Activity {}

	record ParticipantAdded(ActivityMetadata metadata, UUID participantId, String name) implements Activity {}

	record ParticipantRenamed(ActivityMetadata metadata, UUID participantId, Change<String> name) implements Activity {}

	record ParticipantRemoved(ActivityMetadata metadata, UUID participantId, String name) implements Activity {}

	record ParticipantLeft(ActivityMetadata metadata, UUID participantId, String name) implements Activity {}

	/** The original participant ID remains available for historical attribution. */
	record ParticipantReplaced(ActivityMetadata metadata, UUID participantId, UUID replacementId) implements Activity {}

	record TransactionCreated(ActivityMetadata metadata, UUID transactionId, long totalMinor) implements Activity {}

	record TransactionUpdated(ActivityMetadata metadata, UUID transactionId, TransactionChanges changes) implements Activity {}

	record TransactionDeleted(ActivityMetadata metadata, UUID transactionId, long totalMinor) implements Activity {}

	record TransactionReviewed(ActivityMetadata metadata, UUID transactionId) implements Activity {}

	record TransactionImageUpdated(ActivityMetadata metadata, UUID transactionId) implements Activity {}

	record TransactionImageRemoved(ActivityMetadata metadata, UUID transactionId) implements Activity {}

	record InvitationIssued(ActivityMetadata metadata, UUID invitationId) implements Activity {}

	record InvitationRevoked(ActivityMetadata metadata, UUID invitationId) implements Activity {}

	record InvitationAccepted(ActivityMetadata metadata, UUID invitationId) implements Activity {}

	record InvitationRejected(ActivityMetadata metadata, UUID invitationId) implements Activity {}
}
