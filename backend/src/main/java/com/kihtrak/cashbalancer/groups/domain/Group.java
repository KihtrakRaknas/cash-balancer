package com.kihtrak.cashbalancer.groups.domain;

import org.eclipse.collections.api.list.ImmutableList;
import org.eclipse.collections.api.map.ImmutableMap;
import org.eclipse.collections.api.set.ImmutableSet;

import java.util.Currency;
import java.util.Optional;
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
 * @param archivedBy accounts that archived this group at zero net balance. A nonzero
 *                   balance automatically restores the group to that member's active list.
 * @param balances net positions and pairwise obligations in the group currency
 */
public record Group(UUID groupId, String name, Optional<String> description, Currency currency,
		boolean simplifyPayments, Optional<String> imageKey, ImmutableMap<UUID, Member> members,
		ImmutableSet<UUID> archivedBy, Balances balances) {

	/**
	 * A participant's identity within the group. Leaving or removing a placeholder
	 * requires all incoming and outgoing obligations to be settled.
	 *
	 * @param name participant display name
	 * @param placeholder whether the participant represents someone without a linked account
	 * @param active whether the participant can be included in new transactions
	 * @param imageKey storage key for the optional participant image
	 */
	public record Member(String name, boolean placeholder, boolean active, Optional<String> imageKey) {}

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
	 * @param obligations pairwise amounts owed, preserved when payment simplification changes
	 */
	public record Balances(ImmutableMap<UUID, Long> netMinor, ImmutableList<Obligation> obligations) {}
}
