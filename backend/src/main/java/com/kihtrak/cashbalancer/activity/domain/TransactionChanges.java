package com.kihtrak.cashbalancer.activity.domain;

import com.kihtrak.cashbalancer.transactions.domain.ItemizationMode.Adjustments;
import org.eclipse.collections.api.map.ImmutableMap;
import org.eclipse.collections.api.set.ImmutableSet;

import java.time.Instant;
import java.util.Currency;
import java.util.Optional;
import java.util.UUID;

/**
 * Fields affected by one transaction update. Unchanged fields are absent.
 * Items are keyed by item ID. Payers and split changes are keyed by participant ID.
 */
public record TransactionChanges(
		Optional<Change<String>> title,
		Optional<Change<Long>> totalMinor,
		Optional<Change<Instant>> occurredAt,
		Optional<Change<Currency>> originalCurrency,
		Optional<Change<Long>> originalTotalMinor,
		Optional<ImmutableMap<UUID, Change<Long>>> payers,
		Optional<Change<ImmutableSet<UUID>>> participantIds,
		Optional<Change<Mode>> itemizationMode,
		Optional<ImmutableMap<UUID, Change<Item>>> items,
		Optional<Change<Adjustments>> adjustments,
		Optional<ImmutableMap<UUID, Change<Long>>> ratios,
		Optional<ImmutableMap<UUID, Change<Long>>> amountsMinor,
		Optional<Change<UUID>> fromParticipantId,
		Optional<Change<UUID>> toParticipantId,
		Optional<Change<String>> paymentMethod) {

	public enum Mode { NONE, INFORMATIONAL, ALLOCATED }

	/** Informational items omit ratios. Unassigned allocated items have a present, empty map. */
	public record Item(String title, long amountMinor, Optional<ImmutableMap<UUID, Long>> ratios) {}
}
