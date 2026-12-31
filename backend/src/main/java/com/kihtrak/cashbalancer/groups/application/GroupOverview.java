package com.kihtrak.cashbalancer.groups.application;

import com.kihtrak.cashbalancer.groups.domain.Group.Obligation;
import lombok.Builder;
import lombok.NonNull;
import org.eclipse.collections.api.list.ImmutableList;
import org.eclipse.collections.api.map.ImmutableMap;

import java.util.Optional;
import java.util.UUID;

/**
 * A member's view of a group and its payment suggestions.
 *
 * @param summary personalized summary including participants and signed images
 * @param description optional group description
 * @param simplifyPayments whether payments can offset debts across members
 * @param balances signed amounts by participant ID in minor units
 * @param paymentObligations suggested payments under the current settings
 */
@Builder
public record GroupOverview(
		@NonNull GroupSummaryItem summary,
		@NonNull Optional<String> description,
		boolean simplifyPayments,
		@NonNull ImmutableMap<UUID, Long> balances,
		@NonNull ImmutableList<Obligation> paymentObligations) {}
