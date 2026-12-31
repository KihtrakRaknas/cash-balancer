package com.kihtrak.cashbalancer.groups.adapter.out.firebase;

import com.google.cloud.Timestamp;
import com.kihtrak.cashbalancer.groups.adapter.out.firebase.GroupReadData.GroupFields;
import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository.GroupDetails;
import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Maps;
import org.eclipse.collections.api.factory.Sets;
import org.eclipse.collections.api.map.MutableMap;
import org.eclipse.collections.api.set.MutableSet;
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
		MutableSet<UUID> archivedBy = Sets.mutable.empty();
		group.members.forEach((key, member) -> {
			UUID id = UUID.fromString(key);
			if (member.archived) {
				archivedBy.add(id);
			}
			if (member.placeholder) {
				members.put(id, new Group.Member(member.name, true, member.active, Optional.ofNullable(member.imageKey)));
			} else {
				UserProfile profile = source.profiles().get(id);
				members.put(id, new Group.Member(profile.name(), false, member.active, profile.imageKey()));
			}
		});

		Group storedGroup = new Group(source.groupId(), group.name, Optional.ofNullable(group.description),
				Currency.getInstance(group.currency), group.simplifyPayments, Optional.ofNullable(group.imageKey),
				members.toImmutable(), archivedBy.toImmutable(), convertBalances(group));
		Timestamp time = group.lastActivityAt;
		return new GroupDetails(storedGroup, group.revision, Instant.ofEpochSecond(time.getSeconds(), time.getNanos()));
	}

	/** Retains every participant's net balance and the original pairwise obligations. */
	private Group.Balances convertBalances(GroupFields group) {
		MutableMap<UUID, Long> balances = Maps.mutable.empty();
		group.balances.forEach((key, amount) -> balances.put(UUID.fromString(key), amount));
		return new Group.Balances(balances.toImmutable(), Lists.immutable.ofAll(group.obligations).collect(payment ->
				new Group.Obligation(UUID.fromString(payment.from), UUID.fromString(payment.to), payment.amountMinor)));
	}
}
