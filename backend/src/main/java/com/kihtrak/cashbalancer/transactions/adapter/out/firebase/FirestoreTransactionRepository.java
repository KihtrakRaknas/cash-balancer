package com.kihtrak.cashbalancer.transactions.adapter.out.firebase;

import com.google.cloud.firestore.Query;
import com.kihtrak.cashbalancer.infrastructure.firebase.FirestoreAtomicExecutor;
import com.kihtrak.cashbalancer.infrastructure.firebase.FirestoreRepository;
import com.kihtrak.cashbalancer.transactions.application.port.out.TransactionRepository;
import com.kihtrak.cashbalancer.transactions.domain.Transaction;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
@Profile("!local")
class FirestoreTransactionRepository extends FirestoreRepository implements TransactionRepository {

	FirestoreTransactionRepository(FirestoreAtomicExecutor firestoreAtomicExecutor) {
		super(firestoreAtomicExecutor);
	}

	@Override
	public long countPendingReviews(UUID groupId, UUID userId) {
		Query pendingReviews = firestore.collection("groups/" + groupId + "/transactions")
				.whereArrayContains("pendingReviewBy", userId.toString());
		return readQuery(pendingReviews.count()).getCount();
	}

	@Override
	public Page listGroupTransactions(UUID groupId, UUID userId, Filter filter, int limit, Optional<Position> after) {
		throw new UnsupportedOperationException("Transaction history is not implemented yet");
	}

	@Override
	public Optional<TransactionDetails> findTransactionById(UUID groupId, UUID transactionId, UUID userId) {
		throw new UnsupportedOperationException("Transaction details are not implemented yet");
	}

	@Override
	public void createTransaction(Transaction transaction, GroupUpdate groupUpdate) {
		throw new UnsupportedOperationException("Transaction creation is not implemented yet");
	}

	@Override
	public void updateTransaction(Transaction transaction, GroupUpdate groupUpdate) {
		throw new UnsupportedOperationException("Transaction updates are not implemented yet");
	}

	@Override
	public void deleteTransaction(UUID groupId, UUID transactionId, GroupUpdate groupUpdate) {
		throw new UnsupportedOperationException("Transaction deletion is not implemented yet");
	}
}
