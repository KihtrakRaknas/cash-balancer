package com.kihtrak.cashbalancer.infrastructure.firebase;

import com.google.api.core.ApiFuture;
import com.google.api.core.ApiFutures;
import com.google.api.gax.rpc.AlreadyExistsException;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Transaction;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.StaleRevisionException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FirestoreRepositoryTests {

	private static final String EXPECTED_RESULT = "result";

	@Mock
	private Firestore firestore;

	@Mock
	private Transaction.Function<String> operation;

	@Mock
	private ApiFuture<String> pendingCommit;

	@Mock
	private AlreadyExistsException alreadyExistsException;

	@InjectMocks
	private TestFirestoreRepository testFirestoreRepository;

	private static final class TestFirestoreRepository extends FirestoreRepository {
		private TestFirestoreRepository(Firestore firestore) {
			super(firestore);
		}
	}

	@Nested
	class Read {

		/** Verifies that a successful lookup returns its value. */
		@Test
		void returnsLookupResult() {
			assertThat(testFirestoreRepository.read(() -> EXPECTED_RESULT)).isEqualTo(EXPECTED_RESULT);
		}

		/** Verifies that the translated read error retains the provider failure. */
		@Test
		void preservesProviderFailure() {
			IllegalStateException failure = new IllegalStateException("Read failed");

			assertThatThrownBy(() -> testFirestoreRepository.read(() -> ApiFutures.immediateFailedFuture(failure).get()))
					.isInstanceOf(ReadFailureException.class).hasRootCause(failure);
		}

		/** Verifies that an interrupted lookup restores the calling thread's interrupt flag. */
		@Test
		void restoresInterruptFlag() {
			InterruptedException interrupted = new InterruptedException();
			try {
				assertThatThrownBy(() -> testFirestoreRepository.read(() -> {
					throw interrupted;
				})).isInstanceOf(ReadFailureException.class).hasCause(interrupted);
				assertThat(Thread.currentThread().isInterrupted()).isTrue();
			} finally {
				Thread.interrupted();
			}
		}
	}

	@Nested
	class Write {

		/** Verifies that the caller receives the committed transaction result. */
		@Test
		void returnsCommittedResult() {
			when(firestore.runTransaction(operation)).thenReturn(ApiFutures.immediateFuture(EXPECTED_RESULT));

			assertThat(testFirestoreRepository.write(operation)).isEqualTo(EXPECTED_RESULT);
		}

		/** Verifies that a failed commit retains its provider failure. */
		@Test
		void preservesProviderFailure() {
			IllegalStateException failure = new IllegalStateException("Commit failed");
			when(firestore.runTransaction(operation)).thenReturn(ApiFutures.immediateFailedFuture(failure));

			assertThatThrownBy(() -> testFirestoreRepository.write(operation))
					.isInstanceOf(WriteFailureException.class).hasRootCause(failure);
		}

		/** Verifies that a create conflict becomes a duplicate record error. */
		@Test
		void translatesExistingDocument() {
			when(firestore.runTransaction(operation)).thenReturn(ApiFutures.immediateFailedFuture(alreadyExistsException));

			assertThatThrownBy(() -> testFirestoreRepository.write(operation))
					.isInstanceOf(DuplicateRecordException.class).hasRootCause(alreadyExistsException);
		}

		/** Verifies that the transaction preserves a revision conflict raised by the repository. */
		@Test
		void preservesRevisionConflict() {
			StaleRevisionException conflict = new StaleRevisionException("Stale revision");
			when(firestore.runTransaction(operation)).thenReturn(ApiFutures.immediateFailedFuture(conflict));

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
			when(firestore.runTransaction(operation)).thenReturn(pendingCommit);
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
