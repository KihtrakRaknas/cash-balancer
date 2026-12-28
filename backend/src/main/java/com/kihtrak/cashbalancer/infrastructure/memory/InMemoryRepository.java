package com.kihtrak.cashbalancer.infrastructure.memory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Provides rollback for in-memory repositories that participate in an atomic operation.
 * For example, if a service creates a group and then fails to record its activity,
 * the group repository must undo the insertion.
 *
 * <p>Spring supplies all repository beans extending this class to {@link InMemoryAtomicExecutor}.
 * The executor nests calls to {@link #executeWithRollback(Supplier)} so it holds every
 * repository's lock before the service callback runs. If the callback fails, each
 * repository restores its own state as the exception propagates.
 *
 * <p>Subclasses initialize their data and index maps with {@link #createMap()} and
 * synchronize every read and write on the repository instance. Using the same lock
 * prevents other threads from observing partial changes or having their writes
 * overwritten by a rollback. Only registered maps participate in rollback.
 */
public abstract class InMemoryRepository {

	/**
	 * One supplier per registered map. Calling the supplier captures the current
	 * entries and returns a runnable that restores those entries for this attempt.
	 */
	private final List<Supplier<Runnable>> snapshots = new ArrayList<>();

	/**
	 * Creates a map and registers it for future snapshots. Subclasses call this
	 * during initialization, before the first atomic operation.
	 *
	 * <p>Snapshots copy the entries but share the key and value objects. Both must
	 * be immutable because restoring an entry cannot undo an in-place mutation.
	 *
	 * @param <K> key type
	 * @param <V> stored value type
	 * @return an empty map owned by this repository
	 */
	protected final <K, V> Map<K, V> createMap() {
		Map<K, V> entries = new HashMap<>();
		snapshots.add(() -> createRollbackAction(entries));
		return entries;
	}

	/** Captures the map at the start of each atomic operation and defers restoration until failure. */
	private <K, V> Runnable createRollbackAction(Map<K, V> entries) {
		Map<K, V> snapshot = new HashMap<>(entries);
		return () -> restoreSnapshot(entries, snapshot);
	}

	/** Restores the original contents in place so the repository keeps the same map reference. */
	private <K, V> void restoreSnapshot(Map<K, V> entries, Map<K, V> snapshot) {
		entries.clear();
		entries.putAll(snapshot);
	}

	/**
	 * Captures the registered maps under the repository lock and runs the operation
	 * on the same thread. A normal return keeps the changes. If an exception or error
	 * escapes, the original maps are cleared and repopulated before the lock is
	 * released, preserving the map references held by the subclass.
	 *
	 * @param operation callback that acquires the remaining repository locks or,
	 *                  once all locks are held, performs the service's work
	 * @param <T> result type
	 * @return the operation result
	 * @throws RuntimeException if the operation throws one, rethrown after rollback
	 * @throws Error if the operation throws one, rethrown after rollback
	 */
	public synchronized <T> T executeWithRollback(Supplier<T> operation) {
		List<Runnable> rollbacks = snapshots.stream().map(Supplier::get).toList();
		try {
			return operation.get();
		} catch (RuntimeException | Error failure) {
			rollbacks.forEach(Runnable::run);
			throw failure;
		}
	}
}
