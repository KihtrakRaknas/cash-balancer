package com.kihtrak.cashbalancer.activity.domain;

import com.kihtrak.cashbalancer.transactions.domain.Transaction.Adjustments;
import org.eclipse.collections.api.map.ImmutableMap;
import org.eclipse.collections.api.set.ImmutableSet;

import java.time.Instant;
import java.util.Currency;
import java.util.UUID;

/**
 * Fields affected by one transaction update. Unchanged fields are absent.
 * Items are keyed by item ID. Payers and split changes are keyed by participant ID.
 */
public record TransactionChanges(
		Change<String> title,
		Change<Long> totalMinor,
		Change<Instant> occurredAt,
		Change<Currency> originalCurrency,
		Change<Long> originalTotalMinor,
		ImmutableMap<UUID, Change<Long>> payers,
		Change<ImmutableSet<UUID>> participantIds,
		Change<Mode> itemizationMode,
		ImmutableMap<UUID, Change<Item>> items,
		Change<Adjustments> adjustments,
		ImmutableMap<UUID, Change<Long>> ratios,
		ImmutableMap<UUID, Change<Long>> amountsMinor,
		Change<UUID> fromParticipantId,
		Change<UUID> toParticipantId,
		Change<String> paymentMethod) {

	public enum Mode { NONE, INFORMATIONAL, ALLOCATED }

	/** Ratios are absent for informational items and empty for unassigned allocated items. */
	public record Item(String title, long amountMinor, ImmutableMap<UUID, Long> ratios) {}
}
