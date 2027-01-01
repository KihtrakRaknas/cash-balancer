package com.kihtrak.cashbalancer.groups.adapter.out.firebase;

import com.google.cloud.Timestamp;
import com.kihtrak.cashbalancer.groups.adapter.out.firebase.GroupReadData.GroupFields;
import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository.GroupDetails;
import com.kihtrak.cashbalancer.groups.domain.Group;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Maps;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.map.MutableMap;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Currency;
import java.util.Optional;
import java.util.UUID;

@Component
final class GroupReadDataToGroupDetailsConverter implements Converter<GroupReadData, GroupDetails> {

	@Override
	public GroupDetails convert(GroupReadData source) {
		GroupFields group = source.group();
		MutableMap<UUID, Group.Member> members = Maps.mutable.empty();
		group.members.forEach((key, member) -> {
			UUID id = UUID.fromString(key);
			Optional<String> placeholderName = Optional.empty();
			if (member.placeholder) {
				placeholderName = Optional.of(member.name);
			}
			Group.Member participant = Group.Member.builder()
					.active(member.active)
					.archived(member.archived)
					.placeholderName(placeholderName)
					.build();
			members.put(id, participant);
		});

		Group storedGroup = Group.builder()
				.groupId(source.groupId())
				.name(group.name)
				.description(Optional.ofNullable(group.description))
				.currency(Currency.getInstance(group.currency))
				.simplifyPayments(group.simplifyPayments)
				.imageKey(Optional.ofNullable(group.imageKey))
				.members(members.toImmutable())
				.balances(convertBalances(group))
				.build();
		Timestamp time = group.lastActivityAt;
		return new GroupDetails(storedGroup, group.revision, Instant.ofEpochSecond(time.getSeconds(), time.getNanos()));
	}

	/** Retains every participant's net balance and the original pairwise obligations. */
	private Group.Balances convertBalances(GroupFields group) {
		MutableMap<UUID, Long> balances = Maps.mutable.empty();
		group.balances.forEach((key, amount) -> balances.put(UUID.fromString(key), amount));
		MutableList<Group.Obligation> obligations = Lists.mutable.empty();
		group.obligations.forEach((key, amount) -> obligations.add(decodeObligation(key, amount)));
		return new Group.Balances(balances.toImmutable(), obligations.toImmutable());
	}

	/** The sign determines who owes whom. Strict string ordering gives each pair exactly one valid key. */
	private Group.Obligation decodeObligation(String key, long amount) {
		String[] ids = key.split("_", -1);
		if (ids.length != 2 || ids[0].compareTo(ids[1]) >= 0) {
			throw new IllegalArgumentException("Expected two distinct participant IDs in ascending order");
		}
		UUID first = UUID.fromString(ids[0]);
		UUID second = UUID.fromString(ids[1]);
		if (!first.toString().equals(ids[0]) || !second.toString().equals(ids[1])) {
			throw new IllegalArgumentException("Expected canonical lowercase participant UUIDs");
		}
		if (amount == 0) {
			throw new IllegalArgumentException("Settled pairs must be omitted");
		}
		if (amount < 0) {
			return new Group.Obligation(second, first, Math.negateExact(amount));
		}
		return new Group.Obligation(first, second, amount);
	}
}
