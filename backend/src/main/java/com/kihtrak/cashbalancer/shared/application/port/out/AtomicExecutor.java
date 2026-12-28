package com.kihtrak.cashbalancer.shared.application.port.out;

import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;

/** Coordinates a single commit across repositories using the same persistence provider. */
public interface AtomicExecutor {

	/**
	 * Commits all participating writes together. An exception escaping the callback
	 * discards its writes. The provider may retry the entire callback on contention.
	 *
	 * <p>The callback runs synchronously and must perform reads before writes.
	 * Allocate stable IDs and timestamps beforehand and keep external side effects
	 * such as image uploads and notification delivery outside the callback.
	 *
	 * @param operation repository operations to perform together
	 * @throws IllegalStateException if called inside another atomic operation
	 * @throws WriteFailureException if the commit cannot be confirmed
	 */
	void executeAtomically(Runnable operation) throws WriteFailureException;
}
