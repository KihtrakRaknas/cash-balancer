package com.kihtrak.cashbalancer.transactions.domain;

import org.eclipse.collections.api.map.ImmutableMap;
import org.eclipse.collections.api.set.ImmutableSet;

import java.time.Instant;
import java.util.Currency;
import java.util.Optional;
import java.util.UUID;

/**
 * An expense or settlement belonging to one group. Monetary values use integer
 * minor units, such as cents for USD. Items and adjustments use the original
 * currency when present. Balances and expense shares use the group currency.
 *
 * @param groupId group whose balances reflect this transaction
 * @param transactionId client-generated identifier that stays fixed across edits
 * @param createdAt time the server created the transaction
 * @param updatedAt time of the most recent server update
 * @param occurredAt editable time of the expense or payment, used to order transaction history
 * @param totalMinor positive total in the group's currency
 * @param originalCurrencyAmount amount and currency before conversion for a foreign transaction, otherwise empty
 * @param details expense allocation or settlement payment details
 */
public record Transaction(UUID groupId, UUID transactionId, Instant createdAt, Instant updatedAt,
		Instant occurredAt, long totalMinor, Optional<ForeignAmount> originalCurrencyAmount, Details details) {

	/**
	 * The amount before conversion to the group's currency.
	 *
	 * @param currency original transaction currency
	 * @param amountMinor total in minor units of that currency
	 */
	public record ForeignAmount(Currency currency, long amountMinor) {}

	/**
	 * Determines how the transaction affects group balances.
	 */
	public sealed interface Details permits Expense, Settlement {}

	/**
	 * A payment between two distinct members. The amount increases the sender's
	 * net balance and decreases the recipient's. Advances and overpayments are allowed.
	 *
	 * @param fromParticipantId member sending the payment
	 * @param toParticipantId member receiving the payment
	 * @param paymentMethod free-text description of how the payment was made
	 */
	public record Settlement(UUID fromParticipantId, UUID toParticipantId, String paymentMethod)
			implements Details {}

	/**
	 * An expense shared by participants. Each member's net balance changes by
	 * the amount they paid minus their share. A payer can be outside the split.
	 *
	 * @param title display name of the expense
	 * @param payers amounts paid by active members, keyed by ID and totaling the group-currency amount
	 * @param participantIds participants eligible to share the expense, including placeholders
	 * @param itemizationMode how the expense records items and applies the split
	 * @param sharesMinor calculated shares by participant ID, including provisional shares
	 * @param imageKey storage key of the optional receipt image
	 */
	public record Expense(String title, ImmutableMap<UUID, Long> payers, ImmutableSet<UUID> participantIds,
			ItemizationMode itemizationMode, ImmutableMap<UUID, Long> sharesMinor, Optional<String> imageKey) implements Details {}
}
