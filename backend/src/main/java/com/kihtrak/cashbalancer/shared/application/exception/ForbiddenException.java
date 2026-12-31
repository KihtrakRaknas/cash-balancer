package com.kihtrak.cashbalancer.shared.application.exception;

/** A registered account lacks permission for the requested operation. */
public final class ForbiddenException extends RuntimeException {

	/**
	 * Describes the missing permission.
	 *
	 * @param message reason access was denied
	 */
	public ForbiddenException(String message) {
		super(message);
	}
}
