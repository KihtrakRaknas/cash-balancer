package com.kihtrak.cashbalancer.groups.domain;

import lombok.Builder;
import lombok.NonNull;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.list.ImmutableList;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.map.ImmutableMap;

import java.util.Currency;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

/**
 * A group of participants who share expenses and settlements in a single currency.
 * Active account members have equal permissions. Placeholders can participate in
 * transactions before anyone accepts an invitation.
 *
 * @param groupId unique group identifier
 * @param name group display name
 * @param description optional description of the group
 * @param currency ISO 4217 currency fixed at group creation
 * @param simplifyPayments whether payment suggestions can offset debts across multiple members
 * @param imageKey storage key for the optional group image
 * @param members participants keyed by ID, including inactive identities retained for history
 * @param balances net positions and pairwise obligations in the group currency
 */
@Builder(toBuilder = true)
public record Group(UUID groupId, String name, Optional<String> description, Currency currency,
		boolean simplifyPayments, Optional<String> imageKey, ImmutableMap<UUID, Member> members,
		Balances balances) {

	/**
	 * Checks whether an account currently belongs to this group, including archived memberships.
	 *
	 * @param userId registered account ID
	 * @return true for an active member linked to an account
	 */
	public boolean isActiveMember(UUID userId) {
		Member member = members.get(userId);
		return member != null && member.active() && !member.isPlaceholder();
	}

	/**
	 * Adds an active placeholder with a zero balance and preserves existing debts.
	 *
	 * @param participantId new participant identifier
	 * @param name display name stored with this membership
	 * @return the group including the new participant
	 * @throws IllegalArgumentException if the identifier already belongs to a participant
	 */
	public Group addPlaceholder(UUID participantId, String name) {
		if (members.containsKey(participantId)) {
			throw new IllegalArgumentException("Participant already exists");
		}
		Member placeholder = Member.builder()
				.active(true)
				.placeholderName(Optional.of(name))
				.build();
		Balances updatedBalances = new Balances(balances.netMinor().newWithKeyValue(participantId, 0L),
				balances.obligations());
		return toBuilder()
				.members(members.newWithKeyValue(participantId, placeholder))
				.balances(updatedBalances)
				.build();
	}

	/**
	 * Calculates suggested payments without modifying stored balances.
	 *
	 * @return pairwise debts or payments between net debtors and creditors when simplification is enabled
	 */
	public ImmutableList<Obligation> paymentObligations() {
		if (!simplifyPayments) {
			return balances.obligations();
		}
		return calculateSimplifiedPayments();
	}

	/**
	 * Checks both payment directions under the group's current simplification setting.
	 * A zero net balance may still involve payments between separate pairs.
	 *
	 * @param participantId participant whose obligations are being checked
	 * @return true if the participant must send or receive a payment
	 */
	public boolean participantHasOutstandingPayments(UUID participantId) {
		return paymentObligations().anySatisfy(payment ->
				payment.from().equals(participantId) || payment.to().equals(participantId));
	}

	/**
	 * Checks the payments under the current setting, including those involving placeholders.
	 *
	 * @return true if a former participant would have to send or receive money
	 */
	public boolean hasInactivePaymentParticipant() {
		for (Obligation payment : paymentObligations()) {
			if (!members.get(payment.from()).active() || !members.get(payment.to()).active()) {
				return true;
			}
		}
		return false;
	}

	/** Matches net debtors to creditors without changing the stored pairwise obligations. */
	private ImmutableList<Obligation> calculateSimplifiedPayments() {
		// Stable ID ordering gives the same suggestions regardless of database iteration order.
		TreeMap<UUID, Long> debtors = new TreeMap<>();
		TreeMap<UUID, Long> creditors = new TreeMap<>();
		balances.netMinor().forEachKeyValue((id, amount) -> {
			if (amount < 0) {
				debtors.put(id, amount);
			} else if (amount > 0) {
				creditors.put(id, amount);
			}
		});

		MutableList<Obligation> payments = Lists.mutable.empty();
		while (!debtors.isEmpty() && !creditors.isEmpty()) {
			UUID from = debtors.firstKey();
			UUID to = creditors.firstKey();
			// Limit the payment to the smaller of the outstanding debt and the credit.
			// Compare negative values so even Long.MIN_VALUE is safe before negation.
			long amount = -Math.max(debtors.get(from), -creditors.get(to));
			payments.add(new Obligation(from, to, amount));
			if (debtors.merge(from, amount, Long::sum) == 0) {
				debtors.remove(from);
			}
			if (creditors.merge(to, -amount, Long::sum) == 0) {
				creditors.remove(to);
			}
		}
		return payments.toImmutable();
	}

	/**
	 * A participant's identity within the group. Leaving or removing a placeholder
	 * requires all incoming and outgoing obligations to be settled.
	 *
	 * @param active whether the participant can be included in new transactions
	 * @param archived whether this member archived the group at zero balance. A nonzero
	 *                 balance returns the group to this member's active list.
	 * @param placeholderName group-specific display name, absent for linked accounts
	 */
	@Builder(toBuilder = true)
	public record Member(boolean active, boolean archived, @NonNull Optional<String> placeholderName) {

		/**
		 * Identifies participants whose display names belong to the group.
		 *
		 * @return true when the participant has no linked account
		 */
		public boolean isPlaceholder() {
			return placeholderName.isPresent();
		}
	}

	/**
	 * A payment owed by one participant to another.
	 *
	 * @param from participant who owes the payment
	 * @param to participant who is owed the payment
	 * @param amountMinor amount owed in minor units of the group currency
	 */
	public record Obligation(UUID from, UUID to, long amountMinor) {}

	/**
	 * Balances before payment simplification. A member who owes one person the
	 * same amount another person owes them has zero net balance but still has
	 * two outstanding obligations.
	 *
	 * @param netMinor signed balance by participant ID in minor units. Positive values
	 *                 indicate money owed to the participant and negative values indicate debt.
	 * @param obligations one positive net amount per unsettled pair, regardless of direction.
	 *                    Settled pairs are omitted. Payment simplification leaves these entries unchanged.
	 */
	public record Balances(ImmutableMap<UUID, Long> netMinor, ImmutableList<Obligation> obligations) {}
}
