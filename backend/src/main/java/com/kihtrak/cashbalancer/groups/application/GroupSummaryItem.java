package com.kihtrak.cashbalancer.groups.application;

import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import lombok.Builder;
import lombok.NonNull;
import org.eclipse.collections.api.list.ImmutableList;

import java.time.Instant;
import java.util.Currency;
import java.util.Optional;
import java.util.UUID;

/**
 * A group list entry for the requesting account.
 *
 * @param groupId group identifier
 * @param name group display name
 * @param archived whether this account archived the group
 * @param currency group currency
 * @param members all participants, including placeholders and former members
 * @param myBalanceMinor account balance in minor units, positive when owed money
 * @param pendingReviewCount allocated expenses awaiting this account's review
 * @param lastActivityAt most recent group activity
 * @param image temporary download for the group image, if present
 */
@Builder
public record GroupSummaryItem(
		@NonNull UUID groupId,
		@NonNull String name,
		boolean archived,
		@NonNull Currency currency,
		@NonNull ImmutableList<MemberSummary> members,
		long myBalanceMinor,
		long pendingReviewCount,
		@NonNull Instant lastActivityAt,
		@NonNull Optional<ImageDownload> image) {

	/**
	 * A participant as displayed in the group list.
	 *
	 * @param participantId account or placeholder identifier
	 * @param name participant display name
	 * @param placeholder whether this participant has no linked account
	 * @param active whether this participant can join new transactions
	 * @param image temporary download for the participant image, if present
	 */
	@Builder
	public record MemberSummary(
			@NonNull UUID participantId,
			@NonNull String name,
			boolean placeholder,
			boolean active,
			@NonNull Optional<ImageDownload> image) {}
}
