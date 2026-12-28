package com.kihtrak.cashbalancer.infrastructure.firebase;

import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Transaction;
import com.kihtrak.cashbalancer.shared.application.exception.PersistenceException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.shared.application.port.out.AtomicExecutor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.function.Supplier;

/** Binds the SDK transaction to one callback attempt, including when Firestore retries it. */
@Component
@Profile("!local")
public final class FirestoreAtomicExecutor implements AtomicExecutor {

	final Firestore firestore;
	private final ScopedValue<Transaction> transaction = ScopedValue.newInstance();

	public FirestoreAtomicExecutor(Firestore firestore) {
		this.firestore = firestore;
	}

	@Override
	public <T> T executeAtomically(Supplier<T> operation) {
		// Nested calls join the active transaction. Only the outer call commits or retries the work.
		if (transaction.isBound()) {
			return operation.get();
		}
		Transaction.Function<T> transactionAttempt = activeTransaction -> {
			try {
				return ScopedValue.where(transaction, activeTransaction).call(operation::get);
			} catch (ReadFailureException failure) {
				throw new WriteFailureException(
						"Firestore transaction read failed", failure);
			} catch (RuntimeException failure) {
				throw new CallbackFailure(failure);
			}
		};

		try {
			return FirestoreRepository.executeWithWriteErrorHandling(
					() -> firestore.runTransaction(transactionAttempt).get());
		} catch (CallbackFailure failure) {
			// Unwrap the callback failure so callers receive the original application exception
			// even after Firestore passes it through the transaction future.
			throw failure.original;
		}
	}

	/**
	 * Returns the transaction bound to this executor for the current callback attempt.
	 *
	 * @return the active transaction, or empty outside the callback
	 */
	Optional<Transaction> currentTransaction() {
		return transaction.isBound() ? Optional.of(transaction.get()) : Optional.empty();
	}

	/** Preserves application exceptions across the SDK's asynchronous commit boundary. */
	private static final class CallbackFailure extends PersistenceException {
		private final RuntimeException original;

		private CallbackFailure(RuntimeException original) {
			super("Atomic operation failed", original);
			this.original = original;
		}
	}
}
