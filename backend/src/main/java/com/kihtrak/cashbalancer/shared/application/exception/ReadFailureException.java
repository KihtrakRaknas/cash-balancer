package com.kihtrak.cashbalancer.shared.application.exception;

/** A repository could not retrieve or decode stored data. A missing record is a normal lookup result. */
public final class ReadFailureException extends PersistenceException {

	/**
	 * Describes invalid stored data detected without a provider exception.
	 *
	 * @param message description of the invalid data
	 */
	public ReadFailureException(String message) {
		super(message);
	}

	/**
	 * Preserves the underlying failure when translating a provider error.
	 *
	 * @param message description of the failed operation
	 * @param cause original failure
	 */
	public ReadFailureException(String message, Throwable cause) {
		super(message, cause);
	}
}
