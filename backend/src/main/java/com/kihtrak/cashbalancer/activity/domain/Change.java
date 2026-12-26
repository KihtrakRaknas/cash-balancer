package com.kihtrak.cashbalancer.activity.domain;

import java.util.Optional;

/**
 * One field's values before and after an action. For example, a rename records
 * {@code new Change<>(Optional.of("Trips"), Optional.of("Travel"))}.
 * An unchanged field has no change record.
 *
 * @param <T> immutable value type of the field
 * @param oldValue previous value, or empty when the field was added
 * @param newValue replacement value, or empty when the field was removed
 */
public record Change<T>(Optional<T> oldValue, Optional<T> newValue) {}
