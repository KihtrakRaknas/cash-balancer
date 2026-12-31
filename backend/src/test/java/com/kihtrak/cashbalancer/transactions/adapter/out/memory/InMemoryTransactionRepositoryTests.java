package com.kihtrak.cashbalancer.transactions.adapter.out.memory;

import com.kihtrak.cashbalancer.transactions.adapter.out.memory.InMemoryTransactionRepository.TransactionKey;
import com.kihtrak.cashbalancer.transactions.domain.ItemizationMode;
import com.kihtrak.cashbalancer.transactions.domain.Split;
import com.kihtrak.cashbalancer.transactions.domain.Transaction;
import org.eclipse.collections.api.factory.Maps;
import org.eclipse.collections.api.factory.Sets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class InMemoryTransactionRepositoryTests {

	private static final UUID GROUP_ID = UUID.randomUUID();
	private static final UUID OTHER_GROUP_ID = UUID.randomUUID();
	private static final UUID USER_ID = UUID.randomUUID();
	private static final UUID OTHER_ID = UUID.randomUUID();
	private static final ItemizationMode.Allocated UNREVIEWED = new ItemizationMode.Allocated(
			Maps.immutable.empty(), Optional.empty(), Sets.immutable.empty());
	private static final ItemizationMode.Allocated REVIEWED = new ItemizationMode.Allocated(
			Maps.immutable.empty(), Optional.empty(), Sets.immutable.of(USER_ID));
	private static final ItemizationMode.Informational INFORMATIONAL = new ItemizationMode.Informational(
			new Split.Amounts(Maps.immutable.of(USER_ID, 100L)), Maps.immutable.empty(), Optional.empty());
	private static final ItemizationMode.NonItemized WHOLE_BILL = new ItemizationMode.NonItemized(
			new Split.Amounts(Maps.immutable.of(USER_ID, 100L)));

	@InjectMocks
	private InMemoryTransactionRepository inMemoryTransactionRepository;

	/** Only allocated expenses awaiting this participant's review in this group count. */
	@Test
	void countsPendingReviewsForGroupAndParticipant() {
		addExpense(GROUP_ID, USER_ID, UNREVIEWED);
		addExpense(GROUP_ID, USER_ID, REVIEWED);
		addExpense(GROUP_ID, OTHER_ID, UNREVIEWED);
		addExpense(OTHER_GROUP_ID, USER_ID, UNREVIEWED);
		addExpense(GROUP_ID, USER_ID, WHOLE_BILL);
		addExpense(GROUP_ID, USER_ID, INFORMATIONAL);

		assertThat(inMemoryTransactionRepository.countPendingReviews(GROUP_ID, USER_ID)).isEqualTo(1);
	}

	private void addExpense(UUID groupId, UUID participantId, ItemizationMode mode) {
		UUID transactionId = UUID.randomUUID();
		Transaction.Expense expense = new Transaction.Expense("Lunch", Maps.immutable.of(participantId, 100L),
				Sets.immutable.of(participantId), mode, Maps.immutable.of(participantId, 100L), Optional.empty());
		Transaction transaction = new Transaction(groupId, transactionId, Instant.EPOCH, Instant.EPOCH,
				Instant.EPOCH, 100L, Optional.empty(), expense);
		inMemoryTransactionRepository.transactions.put(new TransactionKey(groupId, transactionId), transaction);
	}
}
