package com.kihtrak.cashbalancer.groups.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.Participant;
import com.kihtrak.cashbalancer.groups.application.GroupSummaryItem.MemberSummary;
import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

@Component
final class MemberSummaryToParticipantConverter implements Converter<MemberSummary, Participant> {

	@Override
	public Participant convert(MemberSummary member) {
		Participant participant = new Participant(member.participantId(), member.name(),
				member.placeholder(), member.active());
		if (member.image().isPresent()) {
			ImageDownload image = member.image().get();
			participant.imageUrl(image.url()).imageUrlExpiresAt(image.expiresAt());
		}
		return participant;
	}
}
