package com.kihtrak.cashbalancer.groups.application.port.out;

import com.kihtrak.cashbalancer.shared.application.exception.PersistenceException;

/** An invitation cannot be issued or accepted in the current group state. */
public final class InvitationConflictException extends PersistenceException {

	/**
	 * Describes a failure detected directly by the repository.
	 *
	 * @param message description of the failed operation
	 */
	public InvitationConflictException(String message) {
		super(message);
	}

	/**
	 * Preserves the underlying failure when translating a provider error.
	 *
	 * @param message description of the failed operation
	 * @param cause original failure
	 */
	public InvitationConflictException(String message, Throwable cause) {
		super(message, cause);
	}
}
