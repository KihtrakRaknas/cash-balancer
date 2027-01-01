package com.kihtrak.cashbalancer.groups.domain;

import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Maps;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.Currency;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GroupTests {

	private static final UUID GROUP_ID = UUID.randomUUID();
	private static final UUID ALICE = new UUID(0, 1);
	private static final UUID BOB = new UUID(0, 2);
	private static final UUID GUEST = new UUID(0, 3);
	private static final UUID FORMER = new UUID(0, 4);
	private static final Group.Balances CHAIN = new Group.Balances(
			Maps.immutable.of(ALICE, -10L, BOB, 0L, GUEST, 10L),
			Lists.immutable.of(new Group.Obligation(ALICE, BOB, 10), new Group.Obligation(BOB, GUEST, 10)));
	private static final Group GROUP = group(true, CHAIN);

	@Nested
	class AddPlaceholder {
		private static final UUID PARTICIPANT_ID = UUID.randomUUID();

		/** The new member starts with zero balance and existing obligations stay intact. */
		@Test
		void preservesBalances() {
			Group updated = GROUP.addPlaceholder(PARTICIPANT_ID, "Sam");

			assertThat(updated.members().get(PARTICIPANT_ID)).isEqualTo(Group.Member.builder()
					.active(true)
					.placeholderName(Optional.of("Sam"))
					.build());
			assertThat(updated.balances().netMinor()).isEqualTo(CHAIN.netMinor().newWithKeyValue(PARTICIPANT_ID, 0L));
			assertThat(updated.balances().obligations()).isEqualTo(CHAIN.obligations());
		}

		/** A participant ID retained for history cannot be reused. */
		@Test
		void rejectsExistingParticipantId() {
			assertThatThrownBy(() -> GROUP.addPlaceholder(FORMER, "Sam")).isInstanceOf(IllegalArgumentException.class);
		}
	}

	@Nested
	class HasInactivePaymentParticipant {
		/** An active placeholder can receive a payment. */
		@Test
		void allowsActivePlaceholder() {
			assertThat(GROUP.hasInactivePaymentParticipant()).isFalse();
		}

		/** A payment to a former member blocks the change. */
		@Test
		void detectsFormerRecipient() {
			Group.Balances balances = new Group.Balances(Maps.immutable.of(ALICE, -1L, FORMER, 1L),
					Lists.immutable.of(new Group.Obligation(ALICE, FORMER, 1)));
			assertThat(group(false, balances).hasInactivePaymentParticipant()).isTrue();
		}
	}

	@Nested
	class IsActiveMember {

		/** Archiving a group does not revoke access. */
		@Test
		void acceptsArchivedMembership() {
			assertThat(GROUP.isActiveMember(BOB)).isTrue();
		}

		/** A placeholder cannot authenticate as a group member. */
		@Test
		void excludesPlaceholder() {
			assertThat(GROUP.isActiveMember(GUEST)).isFalse();
		}

		/** Historical membership does not grant access. */
		@Test
		void excludesFormerMember() {
			assertThat(GROUP.isActiveMember(FORMER)).isFalse();
		}
	}

	@Nested
	class ParticipantHasOutstandingPayments {
		/** A debtor still has an outgoing payment. */
		@Test
		void detectsOutgoingPayment() {
			assertThat(GROUP.participantHasOutstandingPayments(ALICE)).isTrue();
		}

		/** A creditor still has an incoming payment. */
		@Test
		void detectsIncomingPayment() {
			assertThat(GROUP.participantHasOutstandingPayments(GUEST)).isTrue();
		}

		/** Without simplification the intermediary owes and is owed money despite a zero net balance. */
		@Test
		void detectsOffsettingDebts() {
			assertThat(group(false, CHAIN).participantHasOutstandingPayments(BOB)).isTrue();
		}

		/** Simplification removes the intermediary from the payment chain. */
		@Test
		void allowsSettledIntermediary() {
			assertThat(GROUP.participantHasOutstandingPayments(BOB)).isFalse();
		}
	}

	@Nested
	class PaymentObligations {

		/** Simplification skips the intermediate member with a zero balance. */
		@Test
		void offsetsPaymentChain() {
			assertThat(GROUP.paymentObligations()).containsExactly(new Group.Obligation(ALICE, GUEST, 10));
		}

		/** Disabling simplification returns the stored immutable obligations directly. */
		@Test
		void returnsStoredObligations() {
			Group group = group(false, CHAIN);
			assertThat(group.paymentObligations()).isSameAs(CHAIN.obligations());
		}

		/** The same debtor can cover multiple creditors without losing a minor unit. */
		@Test
		void splitsPaymentsAcrossCreditors() {
			Group.Balances balances = new Group.Balances(Maps.immutable.of(ALICE, -11L, BOB, 6L, GUEST, 5L),
					Lists.immutable.of(new Group.Obligation(ALICE, BOB, 11), new Group.Obligation(BOB, GUEST, 5)));
			Group group = group(true, balances);
			assertThat(group.paymentObligations()).containsExactly(
					new Group.Obligation(ALICE, BOB, 6), new Group.Obligation(ALICE, GUEST, 5));
		}
	}

	private static Group group(boolean simplify, Group.Balances balances) {
		return new Group(GROUP_ID, "Trip", Optional.empty(), Currency.getInstance("USD"), simplify, Optional.empty(),
				Maps.immutable.of(
						ALICE, Group.Member.builder()
								.active(true)
								.placeholderName(Optional.empty())
								.build(),
						BOB, Group.Member.builder()
								.active(true)
								.archived(true)
								.placeholderName(Optional.empty())
								.build(),
						GUEST, Group.Member.builder()
								.active(true)
								.placeholderName(Optional.of("Guest"))
								.build(),
						FORMER, Group.Member.builder()
								.active(false)
								.placeholderName(Optional.empty())
								.build()
				), balances);
	}
}
