package com.kihtrak.cashbalancer.groups.application;

/** The requested currency is unavailable for monetary transactions. */
public final class UnsupportedCurrencyException extends RuntimeException {

	/**
	 * Identifies the unsupported ISO currency code.
	 *
	 * @param code requested group currency
	 */
	public UnsupportedCurrencyException(String code) {
		super("Unsupported group currency: " + code);
	}
}
