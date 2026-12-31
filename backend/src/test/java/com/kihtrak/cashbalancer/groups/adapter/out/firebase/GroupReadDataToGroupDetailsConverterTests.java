package com.kihtrak.cashbalancer.groups.adapter.out.firebase;

import com.google.cloud.Timestamp;
import com.kihtrak.cashbalancer.groups.adapter.out.firebase.GroupReadData.GroupFields;
import com.kihtrak.cashbalancer.groups.adapter.out.firebase.GroupReadData.MemberFields;
import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository.GroupDetails;
import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Maps;
import org.eclipse.collections.api.factory.Sets;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Currency;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class GroupReadDataToGroupDetailsConverterTests {

	private static final UUID USER_ID = UUID.randomUUID();
	private static final UUID FORMER_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
	private static final UUID GUEST_ID = UUID.fromString("f0000000-0000-4000-8000-000000000002");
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

	@Nested
	class Convert {

		/** A positive amount makes the first UUID the debtor, including across the UUID sign boundary. */
		@Test
		void convertsGroupWithCurrentFormerAndPlaceholderMembers() {
			GroupReadData source = sourceWithObligations(Map.of(FORMER_ID + "_" + GUEST_ID, 25L));

			assertThat(groupReadDataToGroupDetailsConverter.convert(source)).isEqualTo(EXPECTED_DETAILS);
		}

		/** A negative amount reverses the payment while the stored key stays unchanged. */
		@Test
		void reversesNegativePayment() {
			GroupReadData source = sourceWithObligations(Map.of(FORMER_ID + "_" + GUEST_ID, -25L));

			GroupDetails details = groupReadDataToGroupDetailsConverter.convert(source);

			assertThat(details.group().balances().obligations())
					.containsExactly(new Group.Obligation(GUEST_ID, FORMER_ID, 25L));
		}

		/** A settled group has no stored pairs. */
		@Test
		void acceptsEmptyObligations() {
			GroupReadData source = sourceWithObligations(Map.of());

			assertThat(groupReadDataToGroupDetailsConverter.convert(source).group().balances().obligations()).isEmpty();
		}

		/** Rejects the alternative key for an existing pair. */
		@Test
		void rejectsReversedKey() {
			GroupReadData source = sourceWithObligations(Map.of(GUEST_ID + "_" + FORMER_ID, 25L));

			assertThatThrownBy(() -> groupReadDataToGroupDetailsConverter.convert(source))
					.isInstanceOf(IllegalArgumentException.class);
		}

		/** A participant cannot owe themselves money. */
		@Test
		void rejectsSelfPayment() {
			GroupReadData source = sourceWithObligations(Map.of(GUEST_ID + "_" + GUEST_ID, 25L));

			assertThatThrownBy(() -> groupReadDataToGroupDetailsConverter.convert(source))
					.isInstanceOf(IllegalArgumentException.class);
		}

		/** A noncanonical UUID would let the same pair appear under multiple keys. */
		@ParameterizedTest
		@ValueSource(strings = {"1-0-0-0-1", "A0000000-0000-4000-8000-000000000001", "invalid_key"})
		void rejectsInvalidKey(String firstId) {
			GroupReadData source = sourceWithObligations(Map.of(firstId + "_" + GUEST_ID, 25L));

			assertThatThrownBy(() -> groupReadDataToGroupDetailsConverter.convert(source))
					.isInstanceOf(IllegalArgumentException.class);
		}

		/** Settled pairs cannot be stored with an explicit zero. */
		@Test
		void rejectsZero() {
			GroupReadData source = sourceWithObligations(Map.of(FORMER_ID + "_" + GUEST_ID, 0L));

			assertThatThrownBy(() -> groupReadDataToGroupDetailsConverter.convert(source))
					.isInstanceOf(IllegalArgumentException.class);
		}

		/** The magnitude of the minimum signed long cannot fit in a positive obligation. */
		@Test
		void rejectsOverflow() {
			GroupReadData source = sourceWithObligations(Map.of(FORMER_ID + "_" + GUEST_ID, Long.MIN_VALUE));

			assertThatThrownBy(() -> groupReadDataToGroupDetailsConverter.convert(source))
					.isInstanceOf(ArithmeticException.class);
		}
	}

	private GroupReadData sourceWithObligations(Map<String, Long> obligations) {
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
		group.obligations = obligations;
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
		return new GroupReadData(GROUP_ID, group, Map.of(
				USER_ID, USER,
				FORMER_ID, FORMER
		));
	}
}
