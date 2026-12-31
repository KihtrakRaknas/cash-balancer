package com.kihtrak.cashbalancer.infrastructure.firebase;

import com.google.api.gax.rpc.AlreadyExistsException;
import com.google.api.gax.rpc.NotFoundException;
import com.google.cloud.firestore.AggregateQuery;
import com.google.cloud.firestore.AggregateQuerySnapshot;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QuerySnapshot;
import com.google.cloud.firestore.Transaction;
import com.google.cloud.firestore.UpdateBuilder;
import com.google.cloud.firestore.WriteBatch;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.PersistenceException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.RecordNotFoundException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;

import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** Runs Firestore operations and translates provider failures for repository adapters. */
public abstract class FirestoreRepository {

	protected final Firestore firestore;

	protected final FirestoreAtomicExecutor firestoreAtomicExecutor;

	protected FirestoreRepository(FirestoreAtomicExecutor firestoreAtomicExecutor) {
		this.firestoreAtomicExecutor = firestoreAtomicExecutor;
		this.firestore = firestoreAtomicExecutor.firestore;
	}

	/**
	 * Reads a document through the active service transaction so Firestore can detect
	 * concurrent changes. Outside an atomic operation, reads the document directly.
	 *
	 * @param document document to fetch
	 * @return the snapshot, whose {@link DocumentSnapshot#exists()} indicates whether the document exists
	 * @throws ReadFailureException if the read fails or is interrupted
	 */
	protected final DocumentSnapshot readDocument(DocumentReference document) {
		Optional<Transaction> transaction = firestoreAtomicExecutor.currentTransaction();
		if (transaction.isPresent()) {
			return executeWithReadErrorHandling(() -> transaction.get().get(document).get());
		}

		return executeWithReadErrorHandling(() -> document.get().get());
	}

	/**
	 * Runs a query in the active service transaction so its results share the same
	 * snapshot as other reads. Outside an atomic operation, runs the query directly.
	 *
	 * @param query query including any filters, ordering and limits
	 * @return the matching documents, or an empty snapshot if none match
	 * @throws ReadFailureException if the query fails or is interrupted
	 */
	protected final QuerySnapshot readQuery(Query query) {
		Optional<Transaction> transaction = firestoreAtomicExecutor.currentTransaction();
		if (transaction.isPresent()) {
			return executeWithReadErrorHandling(() -> transaction.get().get(query).get());
		}

		return executeWithReadErrorHandling(() -> query.get().get());
	}

	/**
	 * Runs an aggregation using the current transaction's snapshot when available.
	 *
	 * @param query aggregation to execute
	 * @return the snapshot containing the requested aggregate values
	 * @throws ReadFailureException if the query fails or the read is interrupted
	 */
	protected final AggregateQuerySnapshot readQuery(AggregateQuery query) {
		Optional<Transaction> transaction = firestoreAtomicExecutor.currentTransaction();
		if (transaction.isPresent()) {
			return executeWithReadErrorHandling(() -> transaction.get().get(query).get());
		}

		return executeWithReadErrorHandling(() -> query.get().get());
	}

	/**
	 * Translates failures from Firestore reads.
	 * Restores the interrupt flag if the calling thread is interrupted.
	 *
	 * @param operation Firestore read to execute
	 * @param <T> type of the lookup result
	 * @return the result supplied by the operation
	 * @throws ReadFailureException if the read fails or is interrupted
	 */
	private <T> T executeWithReadErrorHandling(Callable<T> operation) {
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
	 * Queues writes in the active transaction or commits a standalone batch immediately.
	 * Use the atomic executor around both reads and writes when the writes depend on reads.
	 *
	 * @param operation writes to queue together
	 * @throws RecordNotFoundException if a write requires a missing document
	 * @throws DuplicateRecordException if a standalone create conflicts with an existing document
	 * @throws WriteFailureException if queuing or committing the writes fails
	 */
	protected final void write(Consumer<UpdateBuilder<?>> operation) {
		Optional<Transaction> transaction = firestoreAtomicExecutor.currentTransaction();
		if (transaction.isPresent()) {
			executeWithWriteErrorHandling(() -> {
				operation.accept(transaction.get());
				return null;
			});
		} else {
			executeWithWriteErrorHandling(() -> {
				WriteBatch batch = firestore.batch();
				operation.accept(batch);
				return batch.commit().get();
			});
		}
	}

	/**
	 * Translates errors from a write or commit without choosing a transaction.
	 * Preserves repository exceptions and restores the interrupt flag on interruption.
	 *
	 * @param operation Firestore operation to execute
	 * @param <T> result type
	 * @return the result of the operation
	 * @throws RecordNotFoundException if a write requires a missing document
	 * @throws DuplicateRecordException if a document to create already exists
	 * @throws WriteFailureException if the operation fails or is interrupted
	 */
	static <T> T executeWithWriteErrorHandling(Callable<T> operation) {
		try {
			return operation.call();
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			throw new WriteFailureException("Firestore write interrupted", interrupted);
		} catch (Exception failure) {
			for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
				if (cause instanceof PersistenceException persistenceFailure) {
					throw persistenceFailure;
				}
				if (cause instanceof NotFoundException) {
					throw new RecordNotFoundException("Firestore document not found", failure);
				}
				if (cause instanceof AlreadyExistsException) {
					throw new DuplicateRecordException("Firestore document already exists", failure);
				}
			}
			throw new WriteFailureException("Firestore write failed", failure);
		}
	}
}
