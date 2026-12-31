package com.kihtrak.cashbalancer.transactions.adapter.out.memory;

import com.kihtrak.cashbalancer.infrastructure.memory.InMemoryRepository;
import com.kihtrak.cashbalancer.transactions.application.port.out.TransactionRepository;
import com.kihtrak.cashbalancer.transactions.domain.ItemizationMode;
import com.kihtrak.cashbalancer.transactions.domain.Transaction;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
@Profile("local")
class InMemoryTransactionRepository extends InMemoryRepository implements TransactionRepository {

	record TransactionKey(UUID groupId, UUID transactionId) {}

	final Map<TransactionKey, Transaction> transactions = createMap();

	@Override
	public synchronized long countPendingReviews(UUID groupId, UUID userId) {
		long pending = 0;
		for (Transaction transaction : transactions.values()) {
			if (transaction.groupId().equals(groupId)
					&& transaction.details() instanceof Transaction.Expense expense
					&& expense.participantIds().contains(userId)
					&& expense.itemizationMode() instanceof ItemizationMode.Allocated allocated
					&& !allocated.reviewedBy().contains(userId)) {
				pending++;
			}
		}
		return pending;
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
