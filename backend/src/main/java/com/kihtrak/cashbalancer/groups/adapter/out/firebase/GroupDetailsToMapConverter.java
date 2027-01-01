package com.kihtrak.cashbalancer.groups.adapter.out.firebase;

import com.google.cloud.Timestamp;
import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository.GroupDetails;
import com.kihtrak.cashbalancer.groups.domain.Group;
import org.springframework.context.annotation.Profile;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/** Stores membership flags for linked accounts and the display details of placeholders. */
@Component
@Profile("!local")
final class GroupDetailsToMapConverter implements Converter<GroupDetails, Map<String, Object>> {

	@Override
	public Map<String, Object> convert(GroupDetails details) {
		Group group = details.group();
		Instant time = details.lastActivityAt();
		Map<String, Object> fields = new HashMap<>();
		fields.put("name", group.name());
		fields.put("currency", group.currency().getCurrencyCode());
		fields.put("simplifyPayments", group.simplifyPayments());
		fields.put("revision", details.revision());
		fields.put("lastActivityAt", Timestamp.ofTimeSecondsAndNanos(time.getEpochSecond(), time.getNano()));
		if (group.description().isPresent()) {
			fields.put("description", group.description().get());
		}
		if (group.imageKey().isPresent()) {
			fields.put("imageKey", group.imageKey().get());
		}
		Map<String, Long> balances = new HashMap<>();
		group.balances().netMinor().forEachKeyValue((id, amount) -> balances.put(id.toString(), amount));
		fields.put("balances", balances);
		fields.put("members", memberFields(group));
		fields.put("obligations", obligationFields(group));
		return fields;
	}

	/** Linked accounts use the profile in the users collection as the source of their name and image. */
	private Map<String, Object> memberFields(Group group) {
		Map<String, Object> members = new HashMap<>();
		group.members().forEachKeyValue((id, member) -> {
			Map<String, Object> fields = new HashMap<>();
			fields.put("active", member.active());
			fields.put("archived", member.archived());
			fields.put("placeholder", member.isPlaceholder());
			if (member.placeholderName().isPresent()) {
				fields.put("name", member.placeholderName().get());
			}
			members.put(id.toString(), fields);
		});
		return members;
	}

	/** The sign records payment direction under the pair's lexicographically ordered UUID key. */
	private Map<String, Long> obligationFields(Group group) {
		Map<String, Long> obligations = new HashMap<>();
		for (Group.Obligation payment : group.balances().obligations()) {
			String from = payment.from().toString();
			String to = payment.to().toString();
			boolean forward = from.compareTo(to) < 0;
			String key = forward ? from + "_" + to : to + "_" + from;
			long amount = forward ? payment.amountMinor() : -payment.amountMinor();
			if (from.equals(to) || payment.amountMinor() <= 0 || obligations.putIfAbsent(key, amount) != null) {
				throw new IllegalArgumentException("Expected one positive obligation per distinct pair");
			}
		}
		return obligations;
	}
}
