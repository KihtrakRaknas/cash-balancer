package com.kihtrak.cashbalancer.infrastructure.memory;

import com.kihtrak.cashbalancer.shared.application.port.out.AtomicExecutor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;

/** Acquires local repository locks in the same order for every operation. */
@Component
@Profile("local")
final class InMemoryAtomicExecutor implements AtomicExecutor {

	private final List<InMemoryRepository> repositories;

	InMemoryAtomicExecutor(List<InMemoryRepository> repositories) {
		this.repositories = List.copyOf(repositories);
	}

	@Override
	public void executeAtomically(Runnable operation) {
		if (Thread.holdsLock(this)) {
			throw new IllegalStateException("Nested atomic operations are not supported");
		}
		synchronized (this) {
			executeWithLocks(0, operation);
		}
	}

	private void executeWithLocks(int index, Runnable operation) {
		if (index == repositories.size()) {
			operation.run();
			return;
		}
		repositories.get(index).executeWithRollback(() -> executeWithLocks(index + 1, operation));
	}
}
