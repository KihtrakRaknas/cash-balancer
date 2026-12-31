package com.kihtrak.cashbalancer.infrastructure.firebase;

import com.google.api.core.ApiFuture;
import com.google.api.core.ApiFutures;
import com.google.api.gax.rpc.AlreadyExistsException;
import com.google.cloud.firestore.AggregateQuery;
import com.google.cloud.firestore.AggregateQuerySnapshot;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QuerySnapshot;
import com.google.cloud.firestore.UpdateBuilder;
import com.google.cloud.firestore.WriteBatch;
import com.google.cloud.firestore.WriteResult;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.StaleRevisionException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FirestoreRepositoryTests {

	@Mock
	private DocumentReference document;

	@Mock
	private DocumentSnapshot documentSnapshot;

	@Mock
	private AggregateQuery aggregateQuery;

	@Mock
	private AggregateQuerySnapshot aggregateQuerySnapshot;

	@Mock
	private Query query;

	@Mock
	private QuerySnapshot querySnapshot;

	@Mock
	private ApiFuture<QuerySnapshot> pendingQuery;

	@Mock
	private Firestore firestore;

	@Mock
	private Consumer<UpdateBuilder<?>> operation;

	@Mock
	private WriteBatch batch;

	@Mock
	private ApiFuture<List<WriteResult>> pendingCommit;

	@Mock
	private AlreadyExistsException alreadyExistsException;

	@InjectMocks
	private TestFirestoreRepository testFirestoreRepository;

	private static final class TestFirestoreRepository extends FirestoreRepository {
		private TestFirestoreRepository(Firestore firestore) {
			super(new FirestoreAtomicExecutor(firestore));
		}
	}

	@Nested
	class ReadDocument {

		/** Standalone document reads do not open a transaction. */
		@Test
		void readsDirectly() {
			when(document.get()).thenReturn(ApiFutures.immediateFuture(documentSnapshot));

			assertThat(testFirestoreRepository.readDocument(document)).isSameAs(documentSnapshot);
			verifyNoInteractions(firestore);
		}

		/** Preserves the cause of an asynchronous document failure. */
		@Test
		void translatesDocumentFailure() {
			IllegalStateException failure = new IllegalStateException("Document read failed");
			when(document.get()).thenReturn(ApiFutures.immediateFailedFuture(failure));

			assertThatThrownBy(() -> testFirestoreRepository.readDocument(document))
					.isInstanceOf(ReadFailureException.class).hasRootCause(failure);
		}
	}

	@Nested
	class ReadQuery {

		/** Standalone queries do not open a transaction. */
		@Test
		void readsDirectly() {
			when(query.get()).thenReturn(ApiFutures.immediateFuture(querySnapshot));

			assertThat(testFirestoreRepository.readQuery(query)).isSameAs(querySnapshot);
			verifyNoInteractions(firestore);
		}

		/** Preserves the cause of an asynchronous query failure. */
		@Test
		void translatesQueryFailure() {
			IllegalStateException failure = new IllegalStateException("Query failed");
			when(query.get()).thenReturn(ApiFutures.immediateFailedFuture(failure));

			assertThatThrownBy(() -> testFirestoreRepository.readQuery(query))
					.isInstanceOf(ReadFailureException.class).hasRootCause(failure);
		}
		/** Verifies that an interrupted query restores the calling thread's interrupt flag. */
		@Test
		void restoresInterruptFlag() throws Exception {
			InterruptedException interrupted = new InterruptedException();
			when(query.get()).thenReturn(pendingQuery);
			when(pendingQuery.get()).thenThrow(interrupted);
			try {
				assertThatThrownBy(() -> testFirestoreRepository.readQuery(query))
						.isInstanceOf(ReadFailureException.class).hasCause(interrupted);
				assertThat(Thread.currentThread().isInterrupted()).isTrue();
			} finally {
				Thread.interrupted();
			}
		}

		/** Standalone aggregations return the full snapshot without opening a transaction. */
		@Test
		void readsAggregateDirectly() {
			when(aggregateQuery.get()).thenReturn(ApiFutures.immediateFuture(aggregateQuerySnapshot));

			assertThat(testFirestoreRepository.readQuery(aggregateQuery)).isSameAs(aggregateQuerySnapshot);
			verifyNoInteractions(firestore);
		}

		/** A failed aggregation preserves the Firestore failure as the root cause. */
		@Test
		void translatesAggregateQueryFailure() {
			IllegalStateException failure = new IllegalStateException("Aggregation failed");
			when(aggregateQuery.get()).thenReturn(ApiFutures.immediateFailedFuture(failure));

			assertThatThrownBy(() -> testFirestoreRepository.readQuery(aggregateQuery))
					.isInstanceOf(ReadFailureException.class).hasRootCause(failure);
		}
	}

	@Nested
	class Write {

		/** Provides a fresh batch for each standalone write. */
		@BeforeEach
		void prepareBatch() {
			when(firestore.batch()).thenReturn(batch);
		}

		/** Commits the batch populated by the repository. */
		@Test
		void commitsStandaloneBatch() {
			when(batch.commit()).thenReturn(ApiFutures.immediateFuture(List.of()));

			testFirestoreRepository.write(operation);

			verify(operation).accept(batch);
			verify(batch).commit();
		}

		/** Verifies that a failed commit retains its provider failure. */
		@Test
		void preservesProviderFailure() {
			IllegalStateException failure = new IllegalStateException("Commit failed");
			when(batch.commit()).thenReturn(ApiFutures.immediateFailedFuture(failure));

			assertThatThrownBy(() -> testFirestoreRepository.write(operation))
					.isInstanceOf(WriteFailureException.class).hasRootCause(failure);
		}

		/** Verifies that a create conflict becomes a duplicate record error. */
		@Test
		void translatesExistingDocument() {
			when(batch.commit()).thenReturn(ApiFutures.immediateFailedFuture(alreadyExistsException));

			assertThatThrownBy(() -> testFirestoreRepository.write(operation))
					.isInstanceOf(DuplicateRecordException.class).hasRootCause(alreadyExistsException);
		}

		/** Verifies that the batch preserves a revision conflict raised by the repository. */
		@Test
		void preservesRevisionConflict() {
			StaleRevisionException conflict = new StaleRevisionException("Stale revision");
			when(batch.commit()).thenReturn(ApiFutures.immediateFailedFuture(conflict));

			assertThatThrownBy(() -> testFirestoreRepository.write(operation)).isSameAs(conflict);
		}

		/**
		 * Verifies that an interrupted wait for a commit restores the interrupt flag.
		 *
		 * @throws Exception if configuring the pending commit fails
		 */
		@Test
		void restoresInterruptFlag() throws Exception {
			InterruptedException interrupted = new InterruptedException();
			when(batch.commit()).thenReturn(pendingCommit);
			when(pendingCommit.get()).thenThrow(interrupted);

			try {
				assertThatThrownBy(() -> testFirestoreRepository.write(operation))
						.isInstanceOf(WriteFailureException.class).hasCause(interrupted);
				assertThat(Thread.currentThread().isInterrupted()).isTrue();
			} finally {
				Thread.interrupted();
			}
		}
	}
}
