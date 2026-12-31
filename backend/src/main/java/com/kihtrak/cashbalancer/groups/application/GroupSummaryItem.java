package com.kihtrak.cashbalancer.groups.application;

import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import lombok.Builder;

import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static java.util.Objects.requireNonNull;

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
public record GroupSummaryItem(UUID groupId, String name, boolean archived, Currency currency,
		List<MemberSummary> members, long myBalanceMinor, long pendingReviewCount,
		Instant lastActivityAt, Optional<ImageDownload> image) {

	/** Validates required fields and snapshots the members when building a summary. */
	public GroupSummaryItem {
		requireNonNull(groupId);
		requireNonNull(name);
		requireNonNull(currency);
		members = List.copyOf(members);
		requireNonNull(lastActivityAt);
		if (image == null) {
			image = Optional.empty();
		}
	}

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
	public record MemberSummary(UUID participantId, String name, boolean placeholder, boolean active,
			Optional<ImageDownload> image) {

		/** Validates the participant and defaults an omitted image to empty. */
		public MemberSummary {
			requireNonNull(participantId);
			requireNonNull(name);
			if (image == null) {
				image = Optional.empty();
			}
		}
	}
}
