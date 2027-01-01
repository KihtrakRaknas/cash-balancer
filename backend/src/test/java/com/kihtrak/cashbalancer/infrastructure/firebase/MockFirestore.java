package com.kihtrak.cashbalancer.infrastructure.firebase;

import com.google.api.core.ApiFuture;
import com.google.api.core.ApiFutures;
import com.google.api.gax.rpc.AlreadyExistsException;
import com.google.api.gax.rpc.NotFoundException;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.FieldPath;
import com.google.cloud.firestore.FieldValue;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.QuerySnapshot;
import com.google.cloud.firestore.Transaction;
import com.google.cloud.firestore.WriteBatch;
import com.google.cloud.firestore.WriteResult;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.lenient;

/** Per-test Mockito fixture for Firestore document reads, equality queries and transactional writes. */
public final class MockFirestore {

	private final Firestore db;

	private final Transaction transaction = mock(Transaction.class);
	private boolean missingUpdateTarget;
	private final Map<String, CollectionReference> collections = new HashMap<>();
	private final Map<DocumentReference, Map<String, Object>> documents = new HashMap<>();
	private final Map<Query, List<QueryDocumentSnapshot>> results = new HashMap<>();

	MockFirestore(Firestore db) {
		this.db = db;
		lenient().when(db.collection(anyString())).thenAnswer(call ->
				collections.computeIfAbsent(call.getArgument(0), ignored -> collection()));
		lenient().when(db.batch()).thenAnswer(call -> batch());
		lenient().when(db.runTransaction(any())).thenAnswer(call -> run(call.getArgument(0)));
		lenient().when(transaction.get(any(DocumentReference.class))).thenAnswer(call ->
				ApiFutures.immediateFuture(snapshot(call.getArgument(0))));
		lenient().when(transaction.get(any(Query.class))).thenAnswer(call -> {
			Query query = call.getArgument(0);
			List<QueryDocumentSnapshot> matches = results.getOrDefault(query, List.of());
			QuerySnapshot snapshot = mock(QuerySnapshot.class);
			lenient().when(snapshot.iterator()).thenReturn(matches.iterator());
			lenient().when(snapshot.isEmpty()).thenReturn(matches.isEmpty());
			lenient().when(snapshot.getDocuments()).thenReturn(matches);
			return ApiFutures.immediateFuture(snapshot);
		});
		lenient().when(transaction.create(any(), anyMap())).thenAnswer(call -> {
			if (documents.putIfAbsent(call.getArgument(0), call.getArgument(1)) != null) {
				throw mock(AlreadyExistsException.class);
			}
			return transaction;
		});
		lenient().when(transaction.set(any(), anyMap())).thenAnswer(call -> {
			documents.put(call.getArgument(0), call.getArgument(1));
			return transaction;
		});
		lenient().when(transaction.update(any(DocumentReference.class), anyMap())).thenAnswer(call -> {
			DocumentReference reference = call.getArgument(0);
			if (!documents.containsKey(reference)) {
				// Firestore checks update preconditions at commit time.
				missingUpdateTarget = true;
				return transaction;
			}
			Map<String, Object> fields = new HashMap<>(documents.get(reference));
			Map<String, Object> changes = call.getArgument(1);
			changes.forEach((key, value) -> {
				if (FieldValue.delete().equals(value)) {
					fields.remove(key);
				} else {
					fields.put(key, value);
				}
			});
			documents.put(reference, fields);
			return transaction;
		});
		lenient().when(transaction.delete(any())).thenAnswer(call -> {
			documents.remove(call.getArgument(0));
			return transaction;
		});
	}

	// Replay queued mutations together using the same rollback logic as transactions.
	private WriteBatch batch() {
		WriteBatch batch = mock(WriteBatch.class);
		List<Runnable> writes = new ArrayList<>();
		lenient().when(batch.create(any(), anyMap())).thenAnswer(call -> {
			writes.add(() -> transaction.create(call.getArgument(0), call.getArgument(1)));
			return batch;
		});
		lenient().when(batch.set(any(), anyMap())).thenAnswer(call -> {
			writes.add(() -> transaction.set(call.getArgument(0), call.getArgument(1)));
			return batch;
		});
		lenient().when(batch.update(any(DocumentReference.class), anyMap())).thenAnswer(call -> {
			writes.add(() -> transaction.update(call.getArgument(0), call.<Map<String, Object>>getArgument(1)));
			return batch;
		});
		lenient().when(batch.delete(any())).thenAnswer(call -> {
			writes.add(() -> transaction.delete(call.getArgument(0)));
			return batch;
		});
		lenient().when(batch.commit()).thenAnswer(call -> run(ignored -> {
			writes.forEach(Runnable::run);
			return List.of();
		}));
		return batch;
	}

	// Serialize commits and discard partial writes on failure.
	private synchronized <T> ApiFuture<T> run(Transaction.Function<T> operation) {
		Map<DocumentReference, Map<String, Object>> before = new HashMap<>(documents);
		try {
			missingUpdateTarget = false;
			T result = operation.updateCallback(transaction);
			if (missingUpdateTarget) {
				throw mock(NotFoundException.class);
			}
			return ApiFutures.immediateFuture(result);
		} catch (Exception failure) {
			documents.clear();
			documents.putAll(before);
			return ApiFutures.immediateFailedFuture(failure);
		}
	}

	private CollectionReference collection() {
		CollectionReference collection = mock(CollectionReference.class);
		Map<String, DocumentReference> references = new ConcurrentHashMap<>();
		lenient().when(collection.document(anyString())).thenAnswer(call ->
				references.computeIfAbsent(call.getArgument(0), this::document));
		lenient().when(collection.whereEqualTo(anyString(), any())).thenAnswer(call -> {
			if (results.containsKey(collection)) {
				return collection;
			}
			return filteredQuery(references.values(), call.getArgument(0), call.getArgument(1));
		});
		lenient().when(collection.whereEqualTo(any(FieldPath.class), any())).thenReturn(collection);
		return collection;
	}

	private Query filteredQuery(Collection<DocumentReference> candidates, String field, Object value) {
		List<DocumentReference> matches = candidates.stream()
				.filter(reference -> value.equals(documents.getOrDefault(reference, Map.of()).get(field)))
				.toList();
		Query query = mock(Query.class);
		lenient().when(query.whereEqualTo(anyString(), any())).thenAnswer(call ->
				filteredQuery(matches, call.getArgument(0), call.getArgument(1)));
		lenient().when(query.limit(1)).thenAnswer(call -> {
			results.put(query, matches.stream().limit(1).map(this::queryDocument).toList());
			return query;
		});
		lenient().when(query.get()).thenAnswer(ignored -> transaction.get(query));
		return query;
	}

	private QueryDocumentSnapshot queryDocument(DocumentReference reference) {
		QueryDocumentSnapshot match = mock(QueryDocumentSnapshot.class);
		lenient().when(match.getId()).thenAnswer(ignored -> reference.getId());
		return match;
	}

	private DocumentReference document(String id) {
		DocumentReference reference = mock(DocumentReference.class);
		lenient().when(reference.getId()).thenReturn(id);
		lenient().when(reference.get()).thenAnswer(call -> ApiFutures.immediateFuture(snapshot(reference)));
		lenient().when(reference.set(anyMap())).thenAnswer(call -> {
			Map<String, Object> fields = call.getArgument(0);
			documents.put(reference, new HashMap<>(fields));
			return ApiFutures.immediateFuture(mock(WriteResult.class));
		});
		return reference;
	}

	private synchronized DocumentSnapshot snapshot(DocumentReference reference) {
		DocumentSnapshot snapshot = mock(DocumentSnapshot.class);
		Map<String, Object> fields = documents.getOrDefault(reference, Map.of());
		lenient().when(snapshot.exists()).thenReturn(documents.containsKey(reference));
		lenient().when(snapshot.getReference()).thenReturn(reference);
		lenient().when(snapshot.getId()).thenAnswer(call -> reference.getId());
		lenient().when(snapshot.getLong(anyString())).thenAnswer(call -> fields.get(call.getArgument(0)));
		lenient().when(snapshot.getString(anyString())).thenAnswer(call -> fields.get(call.getArgument(0)));
		return snapshot;
	}

	/**
	 * Supplies a single result for a collection query so tests can verify writes against it.
	 *
	 * @param collection collection to query
	 * @return the document reference returned by the query
	 */
	public DocumentReference matchingDocument(String collection) {
		QueryDocumentSnapshot match = mock(QueryDocumentSnapshot.class);
		DocumentReference reference = mock(DocumentReference.class);
		lenient().when(match.getReference()).thenReturn(reference);
		results.put(db.collection(collection), List.of(match));
		return reference;
	}

	/**
	 * Exposes transactional writes for Mockito verification.
	 *
	 * @return the transaction mock for this test
	 */
	public Transaction transaction() {
		return transaction;
	}
}
