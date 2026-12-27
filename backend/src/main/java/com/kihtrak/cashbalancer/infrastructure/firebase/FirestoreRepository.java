package com.kihtrak.cashbalancer.infrastructure.firebase;

import com.google.api.gax.rpc.AlreadyExistsException;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Transaction;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.PersistenceException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;

/** Runs Firestore operations and translates provider failures for repository adapters. */
public abstract class FirestoreRepository {

	protected final Firestore firestore;

	protected FirestoreRepository(Firestore firestore) {
		this.firestore = firestore;
	}

	/**
	 * Executes a read and restores the interrupt flag if the caller is interrupted.
	 *
	 * @param operation lookup and conversion to execute
	 * @param <T> type of the lookup result
	 * @return the result supplied by the operation
	 * @throws ReadFailureException if the read fails or is interrupted
	 */
	protected final <T> T read(Callable<T> operation) {
		try {
			return operation.call();
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			throw new ReadFailureException("Firestore read interrupted", interrupted);
		} catch (PersistenceException failure) {
			throw failure;
		} catch (Exception failure) {
			throw new ReadFailureException("Firestore read failed", failure);
		}
	}

	/**
	 * Runs an atomic transaction and preserves repository exceptions raised by the callback.
	 * Firestore may retry the callback on contention.
	 *
	 * @param operation transactional reads and writes
	 * @param <T> type of the transaction result
	 * @return the result of the committed transaction
	 * @throws DuplicateRecordException if a document to create already exists
	 * @throws WriteFailureException if the transaction fails or the caller is interrupted
	 */
	protected final <T> T write(Transaction.Function<T> operation) {
		try {
			return firestore.runTransaction(operation).get();
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			throw new WriteFailureException("Firestore write interrupted", interrupted);
		} catch (ExecutionException | RuntimeException failure) {
			for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
				if (cause instanceof PersistenceException persistenceFailure) {
					throw persistenceFailure;
				}
				if (cause instanceof AlreadyExistsException) {
					throw new DuplicateRecordException("Firestore document already exists", failure);
				}
			}
			throw new WriteFailureException("Firestore write failed", failure);
		}
	}
}
