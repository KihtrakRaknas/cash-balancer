package com.kihtrak.cashbalancer.shared.application.exception;

/** A repository could not retrieve or decode stored data. A missing record is a normal lookup result. */
public final class ReadFailureException extends PersistenceException {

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
