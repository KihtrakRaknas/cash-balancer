package com.kihtrak.cashbalancer.groups.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.GroupSummary;
import com.kihtrak.cashbalancer.generated.model.Participant;
import com.kihtrak.cashbalancer.groups.application.GroupSummaryItem;
import com.kihtrak.cashbalancer.groups.application.GroupSummaryItem.MemberSummary;
import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import org.eclipse.collections.impl.factory.Lists;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.net.URI;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupSummaryItemToGroupSummaryConverterTests {

	private static final UUID USER_ID = UUID.randomUUID();
	private static final UUID GROUP_ID = UUID.randomUUID();
	private static final ImageDownload AVATAR = new ImageDownload(URI.create("https://example.com/avatar"),
			OffsetDateTime.parse("2026-01-01T00:00Z"));
	private static final ImageDownload PHOTO = new ImageDownload(URI.create("https://example.com/photo"), AVATAR.expiresAt());
	private static final MemberSummary MEMBER = MemberSummary.builder()
			.participantId(USER_ID)
			.name("Alice")
			.placeholder(false)
			.active(true)
			.image(Optional.of(AVATAR))
			.build();
	private static final GroupSummaryItem GROUP = GroupSummaryItem.builder()
			.groupId(GROUP_ID)
			.name("Trip")
			.archived(false)
			.currency(Currency.getInstance("USD"))
			.members(Lists.immutable.of(MEMBER))
			.myBalanceMinor(-42)
			.pendingReviewCount(2)
			.lastActivityAt(Instant.EPOCH)
			.image(Optional.of(PHOTO))
			.build();

	@Mock private MemberSummaryToParticipantConverter memberSummaryToParticipantConverter;
	@InjectMocks private GroupSummaryItemToGroupSummaryConverter groupSummaryItemToGroupSummaryConverter;

	/** The response includes the user's totals and signed URLs with their expiration times. */
	@Test
	void mapsGroupAndParticipant() {
		Participant participant = new Participant(USER_ID, "Alice", false, true)
				.imageUrl(AVATAR.url()).imageUrlExpiresAt(AVATAR.expiresAt());
		when(memberSummaryToParticipantConverter.convert(MEMBER)).thenReturn(participant);
		GroupSummary expected = new GroupSummary(GROUP_ID, "Trip", false, "USD", List.of(participant),
				-42L, 2L, Instant.EPOCH.atOffset(ZoneOffset.UTC)).imageUrl(PHOTO.url()).imageUrlExpiresAt(PHOTO.expiresAt());

		assertThat(groupSummaryItemToGroupSummaryConverter.convert(GROUP)).isEqualTo(expected);
	}
}
