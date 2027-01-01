package com.kihtrak.cashbalancer.groups.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.Participant;
import com.kihtrak.cashbalancer.groups.application.GroupSummaryItem.MemberSummary;
import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class MemberSummaryToParticipantConverterTests {

	private static final UUID USER_ID = UUID.randomUUID();
	private static final ImageDownload AVATAR = new ImageDownload(URI.create("https://example.com/avatar"),
			OffsetDateTime.parse("2026-01-01T00:00Z"));
	private static final MemberSummary MEMBER = MemberSummary.builder()
			.participantId(USER_ID)
			.name("Alice")
			.placeholder(false)
			.active(true)
			.image(Optional.of(AVATAR))
			.build();
	private static final MemberSummary PLACEHOLDER = MemberSummary.builder()
			.participantId(UUID.randomUUID())
			.name("Sam")
			.placeholder(true)
			.active(true)
			.image(Optional.empty())
			.build();

	@InjectMocks
	private MemberSummaryToParticipantConverter memberSummaryToParticipantConverter;

	@Nested
	class Convert {
		/** Account members retain their signed image URL and expiry. */
		@Test
		void includesAccountImage() {
			Participant expected = new Participant(USER_ID, "Alice", false, true)
					.imageUrl(AVATAR.url()).imageUrlExpiresAt(AVATAR.expiresAt());

			assertThat(memberSummaryToParticipantConverter.convert(MEMBER)).isEqualTo(expected);
		}

		/** Placeholders have no image properties. */
		@Test
		void omitsPlaceholderImage() {
			Participant expected = new Participant(PLACEHOLDER.participantId(), "Sam", true, true);

			assertThat(memberSummaryToParticipantConverter.convert(PLACEHOLDER)).isEqualTo(expected);
		}
	}
}
