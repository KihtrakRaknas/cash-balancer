package com.kihtrak.cashbalancer.shared.application.exception;

/** Base type for provider-independent repository failures. */
public abstract class PersistenceException extends RuntimeException {

	/**
	 * Describes a failure detected directly by the repository.
	 *
	 * @param message description of the failed operation
	 */
	protected PersistenceException(String message) {
		super(message);
	}

	/**
	 * Preserves the underlying failure when translating a provider error.
	 *
	 * @param message description of the failed operation
	 * @param cause original failure
	 */
	protected PersistenceException(String message, Throwable cause) {
		super(message, cause);
	}
}
