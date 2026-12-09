package com.barry.budgetmanagement.categorization;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Domain event: rules or a manual correction assigned a category to transactions of an account. Lets budgets and alerts react
 * without categorization knowing them.
 *
 * <p>Same delivery as {@code TransactionsSynchronized}: identifiers only, published in the transaction that
 * stores the categories, delivered after commit to {@code @TransactionalEventListener} consumers, which write
 * in a new transaction. A replay of the rules announces again transactions already announced: consumers must
 * be idempotent.
 *
 * @param accountId      account of the transactions
 * @param transactionIds transactions just categorized, never empty
 */
public record TransactionsCategorized(UUID accountId, List<UUID> transactionIds) {

    public TransactionsCategorized {
        Objects.requireNonNull(accountId, "accountId");
        transactionIds = List.copyOf(transactionIds);
        if (transactionIds.isEmpty()) {
            throw new IllegalArgumentException("No transaction categorized");
        }
    }
}
