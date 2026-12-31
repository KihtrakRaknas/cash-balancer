package com.kihtrak.cashbalancer.shared.application.exception;

/** An operation requires a record that does not exist. */
public final class RecordNotFoundException extends PersistenceException {

	/**
	 * Describes a failure detected directly by the repository.
	 *
	 * @param message description of the failed operation
	 */
	public RecordNotFoundException(String message) {
		super(message);
	}

	/**
	 * Preserves the underlying failure when translating a provider error.
	 *
	 * @param message description of the failed operation
	 * @param cause original failure
	 */
	public RecordNotFoundException(String message, Throwable cause) {
		super(message, cause);
	}
}
