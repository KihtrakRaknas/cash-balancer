package com.kihtrak.cashbalancer.shared.application.exception;

import java.util.UUID;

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

	/**
	 * Identifies the resource and revision used for a rejected write.
	 *
	 * @param resourceType resource name, such as {@code Group}
	 * @param resourceId identifier of the affected resource
	 * @param expectedRevision revision supplied by the caller
	 */
	public StaleRevisionException(String resourceType, UUID resourceId, long expectedRevision) {
		this(messageFor(resourceType, resourceId, expectedRevision));
	}

	/**
	 * Preserves the provider failure alongside the resource and revision.
	 *
	 * @param resourceType resource name, such as {@code Group}
	 * @param resourceId identifier of the affected resource
	 * @param expectedRevision revision supplied by the caller
	 * @param cause original failure
	 */
	public StaleRevisionException(String resourceType, UUID resourceId, long expectedRevision, Throwable cause) {
		this(messageFor(resourceType, resourceId, expectedRevision), cause);
	}

	private static String messageFor(String resourceType, UUID resourceId, long expectedRevision) {
		return resourceType + " " + resourceId + " is no longer at revision " + expectedRevision;
	}
}
