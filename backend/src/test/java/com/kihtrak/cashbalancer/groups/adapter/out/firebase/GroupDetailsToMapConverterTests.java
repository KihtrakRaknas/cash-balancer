package com.kihtrak.cashbalancer.groups.adapter.out.firebase;

import com.google.cloud.Timestamp;
import com.kihtrak.cashbalancer.groups.application.port.out.GroupRepository.GroupDetails;
import com.kihtrak.cashbalancer.groups.domain.Group;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Maps;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
class GroupDetailsToMapConverterTests {

	private static final UUID GROUP_ID = UUID.randomUUID();
	private static final UUID USER_ID = new UUID(1, 1);
	private static final UUID GUEST_ID = new UUID(-1, 1);
	private static final Group.Member CREATOR = Group.Member.builder()
			.active(true)
			.placeholderName(Optional.empty())
			.build();
	private static final Group.Member GUEST = Group.Member.builder()
			.active(true)
			.placeholderName(Optional.of("Guest"))
			.build();
	private static final Group.Obligation PAYMENT = new Group.Obligation(GUEST_ID, USER_ID, 25);
	private static final Instant CREATED_AT = Instant.parse("2026-01-01T00:00:00.123456Z");

	@InjectMocks
	private GroupDetailsToMapConverter groupDetailsToMapConverter;

	@Nested
	class Convert {

		/** A new group links its creator without copying profile data or storing absent fields. */
		@Test
		void storesInitialGroup() {
			GroupDetails details = new GroupDetails(groupBuilder().build(), 1, CREATED_AT);
			Map<String, Object> expected = Map.of(
					"name", "Trip",
					"currency", "USD",
					"simplifyPayments", true,
					"revision", 1L,
					"lastActivityAt", Timestamp.ofTimeSecondsAndNanos(CREATED_AT.getEpochSecond(), CREATED_AT.getNano()),
					"members", Map.of(USER_ID.toString(), Map.of(
							"active", true,
							"placeholder", false,
							"archived", false
					)),
					"balances", Map.of(USER_ID.toString(), 0L),
					"obligations", Map.of()
			);

			assertThat(groupDetailsToMapConverter.convert(details)).isEqualTo(expected);
		}

		/** Archiving changes only the requesting member's stored flag. */
		@Test
		void storesArchiveStatusPerMember() {
			Group.Member archived = CREATOR.toBuilder().archived(true).build();
			Group group = groupBuilder().members(Maps.immutable.of(USER_ID, archived, GUEST_ID, GUEST)).build();

			Map<String, Object> fields = groupDetailsToMapConverter.convert(new GroupDetails(group, 2, CREATED_AT));

			Map<?, ?> members = (Map<?, ?>) fields.get("members");
			assertThat(((Map<?, ?>) members.get(USER_ID.toString())).get("archived")).isEqualTo(true);
			assertThat(((Map<?, ?>) members.get(GUEST_ID.toString())).get("archived")).isEqualTo(false);
		}

		/** Only placeholders store a display name in the group document. */
		@Test
		void storesPlaceholderName() {
			Group group = groupBuilder()
					.members(Maps.immutable.of(USER_ID, CREATOR, GUEST_ID, GUEST))
					.description(Optional.of("Summer"))
					.build();
			GroupDetails details = new GroupDetails(group, 1, CREATED_AT);

			Map<String, Object> fields = groupDetailsToMapConverter.convert(details);

			assertThat(fields).containsEntry("description", "Summer");
			Map<?, ?> members = (Map<?, ?>) fields.get("members");
			assertThat(members.get(GUEST_ID.toString())).isEqualTo(Map.of(
					"name", "Guest",
					"placeholder", true,
					"active", true,
					"archived", false
			));
		}

		/** A payment from the lexicographically larger UUID has a negative stored amount. */
		@Test
		void storesSignedPairwisePayment() {
			Group group = groupBuilder()
					.members(Maps.immutable.of(USER_ID, CREATOR, GUEST_ID, GUEST))
					.balances(new Group.Balances(Maps.immutable.of(USER_ID, 25L, GUEST_ID, -25L), Lists.immutable.of(PAYMENT)))
					.build();
			GroupDetails details = new GroupDetails(group, 2, CREATED_AT);

			assertThat(groupDetailsToMapConverter.convert(details))
					.containsEntry("obligations", Map.of(USER_ID + "_" + GUEST_ID, -25L));
		}

		/** Reversing a pair cannot silently overwrite its original obligation. */
		@Test
		void rejectsRepeatedPair() {
			Group group = groupBuilder()
					.members(Maps.immutable.of(USER_ID, CREATOR, GUEST_ID, GUEST))
					.balances(new Group.Balances(Maps.immutable.empty(),
							Lists.immutable.of(PAYMENT, new Group.Obligation(USER_ID, GUEST_ID, 25))))
					.build();
			GroupDetails details = new GroupDetails(group, 2, CREATED_AT);

			assertThatThrownBy(() -> groupDetailsToMapConverter.convert(details))
					.isInstanceOf(IllegalArgumentException.class);
		}
	}

	private Group.GroupBuilder groupBuilder() {
		return Group.builder()
				.groupId(GROUP_ID)
				.name("Trip")
				.description(Optional.empty())
				.currency(Currency.getInstance("USD"))
				.simplifyPayments(true)
				.imageKey(Optional.empty())
				.members(Maps.immutable.of(USER_ID, CREATOR))
				.balances(new Group.Balances(Maps.immutable.of(USER_ID, 0L), Lists.immutable.empty()));
	}
}
