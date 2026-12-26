package com.kihtrak.cashbalancer.shared.application.exception;

/** A conditional write failed because the expected state changed or disappeared. */
public class StaleRevisionException extends PersistenceException {

	/**
	 * Describes a failure detected directly by the repository.
	 *
	 * @param message description of the failed operation
	 */
	public StaleRevisionException(String message) {
		super(message);
	}

	/**
	 * Preserves the underlying failure when translating a provider error.
	 *
	 * @param message description of the failed operation
	 * @param cause original failure
	 */
	public StaleRevisionException(String message, Throwable cause) {
		super(message, cause);
	}
}
