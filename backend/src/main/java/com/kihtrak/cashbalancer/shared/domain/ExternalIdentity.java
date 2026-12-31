package com.kihtrak.cashbalancer.shared.domain;

/**
 * Stable key for an identity from a trusted authentication provider.
 *
 * @param issuer provider that issued the credential
 * @param subject provider's identifier for this user within that issuer
 */
public record ExternalIdentity(String issuer, String subject) {}
