package com.kihtrak.cashbalancer.transactions.adapter.out.firebase;

import com.google.api.core.ApiFutures;
import com.google.cloud.firestore.AggregateQuery;
import com.google.cloud.firestore.AggregateQuerySnapshot;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.Query;
import com.kihtrak.cashbalancer.infrastructure.firebase.FirestoreTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

class FirestoreTransactionRepositoryTests extends FirestoreTestSupport {

	private static final UUID USER_ID = UUID.randomUUID();
	private static final UUID OTHER_ID = UUID.randomUUID();
	private static final UUID GROUP_ID = UUID.randomUUID();
	private static final String TRANSACTIONS = "groups/" + GROUP_ID + "/transactions";

	@Mock
	private Query pendingReviews;

	@Mock
	private AggregateQuery count;

	@Mock
	private AggregateQuerySnapshot result;

	private FirestoreTransactionRepository firestoreTransactionRepository;

	/** Uses the database selected by the Firestore fixture for this test. */
	@BeforeEach
	void setUpRepository() {
		firestoreTransactionRepository = new FirestoreTransactionRepository(firestoreAtomicExecutor);
		if (mockStore.isPresent()) {
			when(mockDatabase.collection(TRANSACTIONS).whereArrayContains("pendingReviewBy", USER_ID.toString()))
					.thenReturn(pendingReviews);
			when(pendingReviews.count()).thenReturn(count);
		}
	}

	@Nested
	class CountPendingReviews {

		/** Only allocated expenses awaiting this user’s review count, regardless of resolution. */
		@Test
		void countsPendingExpensesForParticipant() throws Exception {
			if (mockStore.isPresent()) {
				when(count.get()).thenReturn(ApiFutures.immediateFuture(result));
				when(result.getCount()).thenReturn(2L);
			} else {
				CollectionReference expenses = firestoreForInjection.collection(TRANSACTIONS);
				expenses.add(allocatedExpense(true, List.of(USER_ID.toString()))).get();
				expenses.add(allocatedExpense(false, List.of(USER_ID.toString(), OTHER_ID.toString()))).get();
				expenses.add(allocatedExpense(false, List.of(OTHER_ID.toString()))).get();
				expenses.add(allocatedExpense(true, List.of())).get();
				expenses.add(Map.of("itemizationMode", "none")).get();
				expenses.add(Map.of("itemizationMode", "informational")).get();
			}

			assertThat(firestoreTransactionRepository.countPendingReviews(GROUP_ID, USER_ID)).isEqualTo(2);
		}

		/** An empty group returns zero through the active transaction's aggregate query. */
		@Test
		void countsWithinActiveTransaction() {
			if (mockStore.isPresent()) {
				when(mockStore.get().transaction().get(count)).thenReturn(ApiFutures.immediateFuture(result));
				when(result.getCount()).thenReturn(0L);
			}

			long pending = firestoreAtomicExecutor.executeAtomically(() ->
					firestoreTransactionRepository.countPendingReviews(GROUP_ID, USER_ID));

			assertThat(pending).isZero();
		}
	}

	private Map<String, Object> allocatedExpense(boolean resolved, List<String> pendingReviewBy) {
		return Map.of(
				"itemizationMode", "allocated",
				"participantIds", List.of(USER_ID.toString(), OTHER_ID.toString()),
				"resolved", resolved,
				"pendingReviewBy", pendingReviewBy
		);
	}
}
