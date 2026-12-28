package com.kihtrak.cashbalancer.infrastructure.memory;

import com.kihtrak.cashbalancer.shared.application.port.out.AtomicExecutor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Supplier;

/** Acquires local repository locks in the same order for every operation. */
@Component
@Profile("local")
final class InMemoryAtomicExecutor implements AtomicExecutor {

	private final List<InMemoryRepository> repositories;

	InMemoryAtomicExecutor(List<InMemoryRepository> repositories) {
		this.repositories = List.copyOf(repositories);
	}

	@Override
	public <T> T executeAtomically(Supplier<T> operation) {
		if (Thread.holdsLock(this)) {
			return operation.get();
		}
		synchronized (this) {
			return executeWithLocks(0, operation);
		}
	}

	private <T> T executeWithLocks(int index, Supplier<T> operation) {
		if (index == repositories.size()) {
			return operation.get();
		}
		return repositories.get(index).executeWithRollback(() -> executeWithLocks(index + 1, operation));
	}
}
