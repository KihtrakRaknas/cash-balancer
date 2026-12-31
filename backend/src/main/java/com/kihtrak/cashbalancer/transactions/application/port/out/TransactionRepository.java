package com.kihtrak.cashbalancer.transactions.application.port.out;

import com.kihtrak.cashbalancer.activity.domain.Activity;
import com.kihtrak.cashbalancer.groups.domain.Group;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.StaleRevisionException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.transactions.domain.Transaction;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Scopes reads to active members. Each write checks the group revision and actor membership,
 * persists the transaction change, replaces balances, clears affected archive flags,
 * appends activity and advances the group revision in one commit.
 */
public interface TransactionRepository {

	/**
	 * Optional criteria for allocated expenses.
	 *
	 * @param resolved required resolution state, if specified
	 * @param reviewedByMe required review state for the caller, if specified
	 */
	record Filter(Optional<Boolean> resolved, Optional<Boolean> reviewedByMe) {}

	/**
	 * Exclusive pagination boundary.
	 *
	 * @param occurredAt occurrence time of the last entry
	 * @param transactionId ID used to break timestamp ties
	 */
	record Position(Instant occurredAt, UUID transactionId) {}

	/**
	 * One page of transaction history.
	 *
	 * @param transactions matching transactions in descending order
	 * @param next continuation position, empty on the final page
	 */
	record Page(List<Transaction> transactions, Optional<Position> next) {}

	/**
	 * Transaction and group state at one revision.
	 *
	 * @param transaction stored transaction
	 * @param group owning group
	 * @param groupRevision revision shared by both records
	 */
	record TransactionDetails(Transaction transaction, Group group, long groupRevision) {}

	/**
	 * Group state committed with a transaction change.
	 *
	 * @param expectedGroupRevision group revision used for the calculation
	 * @param balances resulting balances
	 * @param activity entry appended to group history
	 */
	record GroupUpdate(long expectedGroupRevision, Group.Balances balances, Activity activity) {}

	/**
	 * Counts allocated expenses that include the member and lack their review marker.
	 * Both resolved and unresolved allocations count. The group list supplies active memberships.
	 *
	 * @param groupId group containing the expenses
	 * @param userId participant whose pending reviews to count
	 * @return number of expenses awaiting this participant's review
	 * @throws ReadFailureException if the expenses or review markers cannot be read
	 */
	long countPendingReviews(UUID groupId, UUID userId) throws ReadFailureException;

	/**
	 * Lists a page of group transactions, filtered and ordered by occurrence time and ID, both descending.
	 *
	 * @param groupId group containing the transactions
	 * @param userId member whose participation and reviews determine matches
	 * @param filter resolution and review criteria
	 * @param limit maximum number of entries
	 * @param after exclusive position, or empty for the first page
	 * @return a page of matches with a continuation position when more exist
	 * @throws ReadFailureException if the repository cannot load the page
	 */
	Page listGroupTransactions(UUID groupId, UUID userId, Filter filter, int limit, Optional<Position> after)
			throws ReadFailureException;

	/**
	 * Looks up one transaction by ID within the specified group and returns it with the group state.
	 *
	 * @param groupId group to search
	 * @param transactionId transaction to retrieve
	 * @param userId member requesting the transaction
	 * @return an optional {@link TransactionDetails}, empty if the transaction is absent from the member's group
	 * @throws ReadFailureException if the repository cannot load the transaction details
	 */
	Optional<TransactionDetails> findTransactionById(UUID groupId, UUID transactionId, UUID userId)
			throws ReadFailureException;

	/**
	 * Creates a transaction and applies its effects once.
	 *
	 * @param transaction new transaction
	 * @param groupUpdate expected group revision, resulting balances and activity
	 * @throws DuplicateRecordException if the transaction ID already exists
	 * @throws StaleRevisionException if the group changed or was deleted
	 * @throws WriteFailureException if the repository cannot commit the transaction and its effects
	 */
	void createTransaction(Transaction transaction, GroupUpdate groupUpdate)
			throws DuplicateRecordException, StaleRevisionException, WriteFailureException;

	/**
	 * Saves edits, reviews, assignments or receipt image changes.
	 *
	 * @param transaction replacement transaction state
	 * @param groupUpdate expected group revision, resulting balances and activity
	 * @throws StaleRevisionException if the group changed or was deleted
	 * @throws WriteFailureException if the repository cannot commit the update and its effects
	 */
	void updateTransaction(Transaction transaction, GroupUpdate groupUpdate)
			throws StaleRevisionException, WriteFailureException;

	/**
	 * Deletes a transaction and reverses its contribution to balances.
	 *
	 * @param groupId group containing the transaction
	 * @param transactionId transaction to remove
	 * @param groupUpdate expected group revision, resulting balances and activity
	 * @throws StaleRevisionException if the group changed or was deleted
	 * @throws WriteFailureException if the repository cannot commit the deletion and its effects
	 */
	void deleteTransaction(UUID groupId, UUID transactionId, GroupUpdate groupUpdate)
			throws StaleRevisionException, WriteFailureException;
}
