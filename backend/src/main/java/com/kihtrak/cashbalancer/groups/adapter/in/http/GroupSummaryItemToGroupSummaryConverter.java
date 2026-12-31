package com.kihtrak.cashbalancer.groups.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.GroupSummary;
import com.kihtrak.cashbalancer.generated.model.Participant;
import com.kihtrak.cashbalancer.groups.application.GroupSummaryItem;
import com.kihtrak.cashbalancer.groups.application.GroupSummaryItem.MemberSummary;
import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

@Component
final class GroupSummaryItemToGroupSummaryConverter implements Converter<GroupSummaryItem, GroupSummary> {

	@Override
	public GroupSummary convert(GroupSummaryItem group) {
		List<Participant> participants = new ArrayList<>();
		for (MemberSummary member : group.members()) {
			Participant participant = new Participant(member.participantId(), member.name(),
					member.placeholder(), member.active());
			if (member.image().isPresent()) {
				ImageDownload image = member.image().get();
				participant.imageUrl(image.url()).imageUrlExpiresAt(image.expiresAt());
			}
			participants.add(participant);
		}
		GroupSummary result = new GroupSummary(group.groupId(), group.name(), group.archived(),
				group.currency().getCurrencyCode(), participants, group.myBalanceMinor(),
				group.pendingReviewCount(), group.lastActivityAt().atOffset(ZoneOffset.UTC));
		if (group.image().isPresent()) {
			ImageDownload image = group.image().get();
			result.imageUrl(image.url()).imageUrlExpiresAt(image.expiresAt());
		}
		return result;
	}
}
