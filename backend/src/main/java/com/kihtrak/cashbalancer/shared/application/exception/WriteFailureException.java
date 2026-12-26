package com.kihtrak.cashbalancer.shared.application.exception;

/** A repository could not complete or confirm a write. A timeout can leave the commit outcome unknown. */
public final class WriteFailureException extends PersistenceException {

	/**
	 * Preserves the underlying failure when translating a provider error.
	 *
	 * @param message description of the failed operation
	 * @param cause original failure
	 */
	public WriteFailureException(String message, Throwable cause) {
		super(message, cause);
	}
}
