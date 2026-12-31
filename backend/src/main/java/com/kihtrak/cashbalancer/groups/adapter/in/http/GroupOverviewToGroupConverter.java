package com.kihtrak.cashbalancer.groups.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.Balance;
import com.kihtrak.cashbalancer.generated.model.Group;
import com.kihtrak.cashbalancer.generated.model.GroupSettings;
import com.kihtrak.cashbalancer.generated.model.GroupSummary;
import com.kihtrak.cashbalancer.generated.model.PaymentObligation;
import com.kihtrak.cashbalancer.groups.application.GroupOverview;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
final class GroupOverviewToGroupConverter implements Converter<GroupOverview, Group> {

	private final GroupSummaryItemToGroupSummaryConverter groupSummaryItemToGroupSummaryConverter;

	GroupOverviewToGroupConverter(GroupSummaryItemToGroupSummaryConverter groupSummaryItemToGroupSummaryConverter) {
		this.groupSummaryItemToGroupSummaryConverter = groupSummaryItemToGroupSummaryConverter;
	}

	@Override
	public Group convert(GroupOverview overview) {
		GroupSummary summary = groupSummaryItemToGroupSummaryConverter.convert(overview.summary());
		List<Balance> balances = new ArrayList<>();
		overview.balances().forEachKeyValue((id, amount) -> balances.add(new Balance(id, amount)));
		List<PaymentObligation> payments = overview.paymentObligations().stream()
				.map(payment -> new PaymentObligation(payment.from(), payment.to(), payment.amountMinor()))
				.toList();
		Group group = new Group(summary.getGroupId(), summary.getName(), summary.getArchived(),
				summary.getCurrency(), summary.getMembers(), summary.getMyBalanceMinor(),
				summary.getPendingReviewCount(), summary.getLastActivityAt(),
				new GroupSettings(overview.simplifyPayments()), balances, payments);
		if (overview.description().isPresent()) {
			group.description(overview.description().get());
		}
		if (summary.getImageUrl() != null) {
			group.imageUrl(summary.getImageUrl()).imageUrlExpiresAt(summary.getImageUrlExpiresAt());
		}
		return group;
	}
}
