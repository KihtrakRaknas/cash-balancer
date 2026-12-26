package com.kihtrak.cashbalancer.users.application;

import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;

import java.util.Optional;
import java.util.UUID;

/**
 * Identity established by the API security filter.
 *
 * @param identity verified provider identity
 * @param userId internal account ID, absent until registration
 * @param verifiedPhone phone number confirmed by the provider, if any
 */
public record AccountPrincipal(ExternalIdentity identity, Optional<UUID> userId, Optional<String> verifiedPhone) {}
