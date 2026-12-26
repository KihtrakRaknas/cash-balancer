package com.kihtrak.cashbalancer.transactions.domain;

import org.eclipse.collections.api.map.ImmutableMap;

import java.util.UUID;

/**
 * A distribution among expense participants using relative weights or fixed amounts.
 */
public sealed interface Split {

	/**
	 * A weighted split. Equal weights give equal shares.
	 *
	 * @param weights positive weights keyed by participant ID. An empty map is valid
	 *                only for an unassigned item in an allocated expense.
	 */
	record Ratios(ImmutableMap<UUID, Long> weights) implements Split {}

	/**
	 * A fixed split of the entire expense.
	 *
	 * @param amountsMinor nonnegative amounts by participant ID that sum to the group-currency total
	 */
	record Amounts(ImmutableMap<UUID, Long> amountsMinor) implements Split {}
}
