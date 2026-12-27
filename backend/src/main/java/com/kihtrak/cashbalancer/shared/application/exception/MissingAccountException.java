package com.kihtrak.cashbalancer.shared.application.exception;

/** The authenticated identity has no registered account or its account has been deleted. */
public final class MissingAccountException extends PersistenceException {

	/** Indicates that the requested account does not exist. */
	public MissingAccountException() {
		super("Account does not exist");
	}
}
