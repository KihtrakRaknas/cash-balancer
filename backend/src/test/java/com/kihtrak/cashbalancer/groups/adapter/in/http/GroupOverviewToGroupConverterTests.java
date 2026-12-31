package com.kihtrak.cashbalancer.groups.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.Balance;
import com.kihtrak.cashbalancer.generated.model.Group;
import com.kihtrak.cashbalancer.generated.model.GroupSettings;
import com.kihtrak.cashbalancer.generated.model.GroupSummary;
import com.kihtrak.cashbalancer.generated.model.PaymentObligation;
import com.kihtrak.cashbalancer.groups.application.GroupOverview;
import com.kihtrak.cashbalancer.groups.application.GroupSummaryItem;
import com.kihtrak.cashbalancer.groups.domain.Group.Obligation;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Maps;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupOverviewToGroupConverterTests {

	private static final UUID GROUP_ID = UUID.randomUUID();
	private static final UUID PAYER = UUID.randomUUID();
	private static final UUID RECIPIENT = UUID.randomUUID();
	private static final OffsetDateTime TIME = OffsetDateTime.parse("2026-01-01T00:00Z");
	private static final URI PHOTO = URI.create("https://example.com/photo");

	@Mock
	private GroupSummaryItemToGroupSummaryConverter groupSummaryItemToGroupSummaryConverter;

	@Mock
	private GroupSummaryItem groupSummaryItem;

	@InjectMocks
	private GroupOverviewToGroupConverter groupOverviewToGroupConverter;

	/** The response extends the summary with settings, signed balances and suggested payments. */
	@Test
	void convertsGroupOverview() {
		GroupSummary summary = new GroupSummary(GROUP_ID, "Trip", false, "USD", List.of(), -12L, 1L, TIME)
				.imageUrl(PHOTO).imageUrlExpiresAt(TIME.plusHours(1));
		when(groupSummaryItemToGroupSummaryConverter.convert(groupSummaryItem)).thenReturn(summary);
		GroupOverview overview = GroupOverview.builder()
				.summary(groupSummaryItem)
				.description(Optional.of("Summer"))
				.simplifyPayments(true)
				.balances(Maps.immutable.of(PAYER, -12L, RECIPIENT, 12L))
				.paymentObligations(Lists.immutable.of(new Obligation(PAYER, RECIPIENT, 12)))
				.build();

		Group result = groupOverviewToGroupConverter.convert(overview);

		assertThat(result.getBalances()).containsExactlyInAnyOrder(new Balance(PAYER, -12L), new Balance(RECIPIENT, 12L));
		Group expected = new Group(GROUP_ID, "Trip", false, "USD", List.of(), -12L, 1L, TIME,
				new GroupSettings(true), result.getBalances(), List.of(new PaymentObligation(PAYER, RECIPIENT, 12L)))
				.description("Summer").imageUrl(PHOTO).imageUrlExpiresAt(TIME.plusHours(1));
		assertThat(result).isEqualTo(expected);
	}
}
