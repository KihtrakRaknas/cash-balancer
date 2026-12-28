package com.kihtrak.cashbalancer.shared.application.port.out;

import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.RecordNotFoundException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;

import java.util.function.Supplier;

/** Coordinates a single commit across repositories using the same persistence provider. */
public interface AtomicExecutor {

	/**
	 * Commits all participating writes together. Nested calls join the outer operation.
	 * An exception escaping the outer callback discards its writes.
	 * The provider may retry the entire callback on contention.
	 *
	 * <p>The callback runs synchronously and must perform reads before writes.
	 * Allocate stable IDs and timestamps beforehand and keep external side effects
	 * such as image uploads and notification delivery outside the callback.
	 *
	 * @param operation repository operations to perform together
	 * @param <T> result type
	 * @return the successful attempt's result, pending commit for nested calls
	 * @throws ReadFailureException if a repository read fails during the operation
	 * @throws RecordNotFoundException if a write requires a missing record at commit time
	 * @throws WriteFailureException if the commit cannot be confirmed
	 */
	<T> T executeAtomically(Supplier<T> operation)
			throws ReadFailureException, RecordNotFoundException, WriteFailureException;

	/**
	 * Runs a void operation with the same commit and retry rules as {@link #executeAtomically(Supplier)}.
	 *
	 * @param operation repository operations to perform together
	 * @throws ReadFailureException if a repository read fails during the operation
	 * @throws RecordNotFoundException if a write requires a missing record at commit time
	 * @throws WriteFailureException if the commit cannot be confirmed
	 */
	default void executeAtomically(Runnable operation)
			throws ReadFailureException, RecordNotFoundException, WriteFailureException {
		executeAtomically(() -> {
			operation.run();
			return null;
		});
	}
}
