package com.kihtrak.cashbalancer.groups.adapter.out.firebase;

import com.google.cloud.Timestamp;
import com.kihtrak.cashbalancer.groups.adapter.out.firebase.GroupReadData.GroupFields;
import com.kihtrak.cashbalancer.groups.adapter.out.firebase.GroupReadData.MemberFields;
import com.kihtrak.cashbalancer.groups.adapter.out.firebase.GroupReadData.ObligationFields;
import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository.GroupDetails;
import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Maps;
import org.eclipse.collections.api.factory.Sets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class GroupReadDataToGroupDetailsConverterTests {

	private static final UUID USER_ID = UUID.randomUUID();
	private static final UUID FORMER_ID = UUID.randomUUID();
	private static final UUID GUEST_ID = UUID.randomUUID();
	private static final UUID GROUP_ID = UUID.randomUUID();
	private static final UserProfile USER = new UserProfile(USER_ID, "Alice", "alice", Optional.empty(), Optional.of("avatar"));
	private static final UserProfile FORMER = new UserProfile(FORMER_ID, "Bob", "bob", Optional.empty(), Optional.empty());
	private static final Group EXPECTED_GROUP = new Group(GROUP_ID, "Trip", Optional.of("Weekend"),
			Currency.getInstance("USD"), true, Optional.of("photo"), Maps.immutable.of(
					USER_ID, new Group.Member("Alice", false, true, USER.imageKey()),
					FORMER_ID, new Group.Member("Bob", false, false, Optional.empty()),
					GUEST_ID, new Group.Member("Guest", true, true, Optional.empty())),
			Sets.immutable.of(USER_ID), new Group.Balances(Maps.immutable.of(FORMER_ID, -25L, GUEST_ID, 25L),
					Lists.immutable.of(new Group.Obligation(FORMER_ID, GUEST_ID, 25L))));
	private static final GroupDetails EXPECTED_DETAILS = new GroupDetails(EXPECTED_GROUP, 3, Instant.EPOCH);

	@InjectMocks
	private GroupReadDataToGroupDetailsConverter groupReadDataToGroupDetailsConverter;

	/** Linked accounts use their profiles while placeholders retain their group-specific identity. */
	@Test
	void convertsGroupWithCurrentFormerAndPlaceholderMembers() {
		GroupReadData source = new GroupReadData(GROUP_ID, groupFields(), Map.of(
				USER_ID, USER,
				FORMER_ID, FORMER
		));

		assertThat(groupReadDataToGroupDetailsConverter.convert(source)).isEqualTo(EXPECTED_DETAILS);
	}

	private GroupFields groupFields() {
		GroupFields group = new GroupFields();
		group.name = "Trip";
		group.currency = "USD";
		group.description = "Weekend";
		group.simplifyPayments = true;
		group.imageKey = "photo";
		group.revision = 3;
		group.lastActivityAt = Timestamp.ofTimeSecondsAndNanos(0, 0);
		group.balances = Map.of(
				FORMER_ID.toString(), -25L,
				GUEST_ID.toString(), 25L
		);
		ObligationFields payment = new ObligationFields();
		payment.from = FORMER_ID.toString();
		payment.to = GUEST_ID.toString();
		payment.amountMinor = 25L;
		group.obligations = List.of(payment);
		MemberFields user = new MemberFields();
		user.active = true;
		user.archived = true;
		MemberFields guest = new MemberFields();
		guest.active = true;
		guest.placeholder = true;
		guest.name = "Guest";
		group.members = Map.of(
				USER_ID.toString(), user,
				FORMER_ID.toString(), new MemberFields(),
				GUEST_ID.toString(), guest
		);
		return group;
	}
}
