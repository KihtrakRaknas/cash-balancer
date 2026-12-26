package com.kihtrak.cashbalancer.shared.application.exception;

/** A write conflicts with an existing record ID or another unique value. */
public final class DuplicateRecordException extends PersistenceException {

	/**
	 * Describes a failure detected directly by the repository.
	 *
	 * @param message description of the failed operation
	 */
	public DuplicateRecordException(String message) {
		super(message);
	}

	/**
	 * Preserves the underlying failure when translating a provider error.
	 *
	 * @param message description of the failed operation
	 * @param cause original failure
	 */
	public DuplicateRecordException(String message, Throwable cause) {
		super(message, cause);
	}
}
