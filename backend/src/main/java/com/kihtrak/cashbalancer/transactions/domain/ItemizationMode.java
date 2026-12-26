package com.kihtrak.cashbalancer.transactions.domain;

import org.eclipse.collections.api.map.ImmutableMap;
import org.eclipse.collections.api.set.ImmutableSet;

import java.util.Optional;
import java.util.UUID;

/**
 * Determines whether the split applies to the whole bill or individual items.
 * Exact shares are converted before rounding. Tied remainders rotate across
 * transactions and stay with the same participants for unchanged allocations.
 */
public sealed interface ItemizationMode {

	/**
	 * An expense split without an itemized bill.
	 *
	 * @param split allocation of the entire total
	 */
	record NonItemized(Split split) implements ItemizationMode {}

	/**
	 * An itemized bill whose items describe the purchase without affecting the split.
	 *
	 * @param split allocation of the entire total
	 * @param items receipt lines keyed by item ID
	 * @param adjustments optional bill-wide charges and discount
	 */
	record Informational(Split split, ImmutableMap<UUID, Item> items, Optional<Adjustments> adjustments)
			implements ItemizationMode {}

	/**
	 * An expense split by item. Unassigned items are shared provisionally among
	 * unreviewed participants, or everyone if all have reviewed. These shares
	 * affect balances immediately. The expense remains unresolved until every
	 * item has an explicit assignment.
	 *
	 * @param items receipt lines and their assignments, keyed by item ID
	 * @param adjustments optional bill-wide amounts distributed in proportion to
	 *                    each participant's subtotal before adjustments
	 * @param reviewedBy IDs of participants who have reviewed the current bill
	 */
	record Allocated(ImmutableMap<UUID, AllocatedItem> items,
			Optional<Adjustments> adjustments, ImmutableSet<UUID> reviewedBy) implements ItemizationMode {}

	/**
	 * One receipt line in the bill's currency.
	 *
	 * @param title item display name
	 * @param amountMinor line amount after item-specific discounts and before bill-wide adjustments
	 */
	record Item(String title, long amountMinor) {}

	/**
	 * A receipt line with its own distribution.
	 *
	 * @param item receipt line being split
	 * @param split relative weights for the participants sharing this item
	 */
	record AllocatedItem(Item item, Split.Ratios split) {}

	/**
	 * Bill-wide amounts in the same currency as the items. The item subtotal
	 * plus tax and tip minus the discount equals the bill total.
	 *
	 * @param taxMinor optional tax added to the subtotal
	 * @param tipMinor optional tip added to the subtotal
	 * @param discountMinor optional general discount deducted from the bill
	 */
	record Adjustments(Optional<Long> taxMinor, Optional<Long> tipMinor, Optional<Long> discountMinor) {}
}
