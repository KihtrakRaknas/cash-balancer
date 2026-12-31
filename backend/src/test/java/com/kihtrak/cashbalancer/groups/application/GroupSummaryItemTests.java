package com.kihtrak.cashbalancer.groups.application;

import com.kihtrak.cashbalancer.groups.application.GroupSummaryItem.MemberSummary;
import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class GroupSummaryItemTests {

	private static final UUID GROUP_ID = UUID.randomUUID();
	private static final Currency USD = Currency.getInstance("USD");
	private static final MemberSummary MEMBER = MemberSummary.builder()
			.participantId(UUID.randomUUID())
			.name("Alice")
			.placeholder(false)
			.active(true)
			.build();
	private static final ImageDownload PHOTO = new ImageDownload(URI.create("https://example.com/photo"),
			OffsetDateTime.parse("2026-01-01T00:00Z"));

	/** The builder preserves the named values and snapshots the member list. */
	@Test
	void buildsGroupSummary() {
		List<MemberSummary> members = new ArrayList<>(List.of(MEMBER));
		GroupSummaryItem summary = GroupSummaryItem.builder()
				.groupId(GROUP_ID)
				.name("Trip")
				.archived(true)
				.currency(USD)
				.members(members)
				.myBalanceMinor(0)
				.pendingReviewCount(2)
				.lastActivityAt(Instant.EPOCH)
				.image(Optional.of(PHOTO))
				.build();

		members.clear();
		assertThat(summary.groupId()).isEqualTo(GROUP_ID);
		assertThat(summary.name()).isEqualTo("Trip");
		assertThat(summary.archived()).isTrue();
		assertThat(summary.currency()).isEqualTo(USD);
		assertThat(summary.members()).containsExactly(MEMBER);
		assertThat(summary.members().getFirst().image()).isEmpty();
		assertThat(summary.myBalanceMinor()).isZero();
		assertThat(summary.pendingReviewCount()).isEqualTo(2);
		assertThat(summary.lastActivityAt()).isEqualTo(Instant.EPOCH);
		assertThat(summary.image()).contains(PHOTO);
	}
}
