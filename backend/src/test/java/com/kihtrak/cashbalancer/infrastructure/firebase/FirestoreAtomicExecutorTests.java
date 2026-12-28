package com.kihtrak.cashbalancer.infrastructure.firebase;

import com.google.api.core.ApiFutures;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QuerySnapshot;
import com.google.cloud.firestore.Transaction;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class FirestoreAtomicExecutorTests extends FirestoreTestSupport {

	private static final String GROUP_ID = "group";
	private static final String ACTIVITY_ID = "activity";
	private static final Map<String, Object> GROUP = Map.of("name", "Trip");
	private static final Map<String, Object> ACTIVITY = Map.of("action", "groupCreated");

	@Mock
	private Transaction firstAttempt;

	@Mock
	private Transaction retry;

	@Mock
	private DocumentReference document;

	@Mock
	private DocumentSnapshot documentSnapshot;

	@Mock
	private Query query;

	@Mock
	private QuerySnapshot querySnapshot;

	private TestRepository groups;
	private TestRepository activities;
	private DocumentReference group;
	private DocumentReference activity;

	private static final class TestRepository extends FirestoreRepository {
		private TestRepository(FirestoreAtomicExecutor firestoreAtomicExecutor) {
			super(firestoreAtomicExecutor);
		}

		private void create(DocumentReference reference, Map<String, Object> fields) {
			write(writer -> writer.create(reference, fields));
		}
	}

	/** Connects both repositories to the same isolated database. */
	@BeforeEach
	void setUpRepositories() {
		groups = new TestRepository(firestoreAtomicExecutor);
		activities = new TestRepository(firestoreAtomicExecutor);
		group = firestoreForInjection.collection("groups").document(GROUP_ID);
		activity = firestoreForInjection.collection("groups/" + GROUP_ID + "/activity").document(ACTIVITY_ID);
	}

	@Nested
	class ExecuteAtomically {

		/** Document and query reads use the same transaction as the service callback. */
		@Test
		void readsThroughActiveTransaction() {
			TestRepository repository = new TestRepository(mockBackedExecutor);
			when(firstAttempt.get(document)).thenReturn(ApiFutures.immediateFuture(documentSnapshot));
			when(firstAttempt.get(query)).thenReturn(ApiFutures.immediateFuture(querySnapshot));
			doAnswer(call -> {
				Transaction.Function<Void> callback = call.getArgument(0);
				callback.updateCallback(firstAttempt);
				return ApiFutures.immediateFuture(null);
			}).when(mockDatabase).runTransaction(any());

			mockBackedExecutor.executeAtomically(() -> {
				assertThat(repository.readDocument(document)).isSameAs(documentSnapshot);
				assertThat(repository.readQuery(query)).isSameAs(querySnapshot);
			});

			verifyNoInteractions(document, query);
		}

		/** A failed read reaches the caller unchanged, even inside a nested operation. */
		@Test
		void preservesReadFailure() {
			ReadFailureException failure = new ReadFailureException("Group lookup failed");

			assertThatThrownBy(() -> firestoreAtomicExecutor.executeAtomically(() -> {
				firestoreAtomicExecutor.executeAtomically(() -> {
					throw failure;
				});
			})).isSameAs(failure);
		}

		/** Commits both repository writes together. */
		@Test
		void commitsBothWrites() throws Exception {
			firestoreAtomicExecutor.executeAtomically(() -> {
				groups.create(group, GROUP);
				activities.create(activity, ACTIVITY);
			});

			assertThat(group.get().get().exists()).isTrue();
			assertThat(activity.get().get().exists()).isTrue();
		}

		/** The group stays absent when the activity ID is already taken. */
		@Test
		void rollsBackOnActivityConflict() throws Exception {
			activities.create(activity, ACTIVITY);

			assertThatThrownBy(() -> firestoreAtomicExecutor.executeAtomically(() -> {
				groups.create(group, GROUP);
				activities.create(activity, ACTIVITY);
			})).isInstanceOf(DuplicateRecordException.class);

			assertThat(group.get().get().exists()).isFalse();
			assertThat(activity.get().get().exists()).isTrue();
		}

		/** A failed callback releases its context and preserves the application exception. */
		@Test
		void discardsFailedAttempt() throws Exception {
			IllegalArgumentException failure = new IllegalArgumentException("Invalid group");
			assertThatThrownBy(() -> firestoreAtomicExecutor.executeAtomically(() -> {
				groups.create(group, GROUP);
				throw failure;
			})).isSameAs(failure);

			assertThat(group.get().get().exists()).isFalse();
			groups.create(group, GROUP);
			assertThat(group.get().get().exists()).isTrue();
		}

		/** A nested result is available to the outer callback. */
		@Test
		void returnsNestedResult() {
			String result = firestoreAtomicExecutor.executeAtomically(() ->
					firestoreAtomicExecutor.executeAtomically(() -> GROUP_ID));

			assertThat(result).isEqualTo(GROUP_ID);
		}

		/** A nested write cannot commit independently of its caller. */
		@Test
		void rollsBackNestedWrite() throws Exception {
			IllegalArgumentException failure = new IllegalArgumentException("Cancelled");
			assertThatThrownBy(() -> firestoreAtomicExecutor.executeAtomically(() -> {
				firestoreAtomicExecutor.executeAtomically(() -> groups.create(group, GROUP));
				throw failure;
			})).isSameAs(failure);

			assertThat(group.get().get().exists()).isFalse();
		}

		/** Each retry uses the transaction supplied for that specific attempt. */
		@Test
		void bindsEachRetrySeparately() {
			doAnswer(call -> {
				Transaction.Function<Void> callback = call.getArgument(0);
				callback.updateCallback(firstAttempt);
				callback.updateCallback(retry);
				return ApiFutures.immediateFuture(null);
			}).when(mockDatabase).runTransaction(any());

			TestRepository repository = new TestRepository(mockBackedExecutor);
			mockBackedExecutor.executeAtomically(() -> repository.create(group, GROUP));

			verify(firstAttempt).create(group, GROUP);
			verify(retry).create(group, GROUP);
			assertThat(mockBackedExecutor.currentTransaction()).isEmpty();
		}
	}

	/** Another executor cannot see the active scope, even when it uses the same client. */
	@Test
	void currentTransactionIsIsolatedPerExecutor() {
		FirestoreAtomicExecutor otherExecutor = new FirestoreAtomicExecutor(mockDatabase);
		doAnswer(call -> {
			Transaction.Function<Void> callback = call.getArgument(0);
			callback.updateCallback(firstAttempt);
			return ApiFutures.immediateFuture(null);
		}).when(mockDatabase).runTransaction(any());

		mockBackedExecutor.executeAtomically(() -> {
			assertThat(mockBackedExecutor.currentTransaction()).containsSame(firstAttempt);
			assertThat(otherExecutor.currentTransaction()).isEmpty();
		});

		assertThat(mockBackedExecutor.currentTransaction()).isEmpty();
	}
}
