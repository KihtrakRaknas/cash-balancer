package com.kihtrak.cashbalancer.activity.domain;

/**
 * One field's values before and after an action. For example, a rename records
 * {@code new Change<>("Trips", "Travel")}. Omit the change for an unchanged field.
 *
 * @param <T> immutable value type of the field
 * @param oldValue previous value, or {@code null} when the field was added
 * @param newValue replacement value, or {@code null} when the field was removed
 */
public record Change<T>(T oldValue, T newValue) {}
