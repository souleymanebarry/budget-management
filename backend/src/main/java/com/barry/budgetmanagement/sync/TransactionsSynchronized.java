package com.barry.budgetmanagement.sync;

import java.util.Objects;
import java.util.UUID;

/**
 * Domain event: a sync of an account succeeded and its transactions are stored. Lets categorization, budgets
 * and alerts react to new transactions without the sync knowing them.
 *
 * <p>Holds identifiers only, never bank data, so that it can later go through a message broker unchanged.
 * The transactions written by the sync are those whose {@code sync_run_id} is {@link #syncRunId()}: the new
 * booked ones, and the pending and scheduled ones reinserted (they are replaced at each sync).
 *
 * <p>Published in the transaction of the sync. Consumers listen with
 * {@code @TransactionalEventListener} (after commit, the default phase): they never see data that is rolled
 * back, and a failing consumer does not undo the sync. A consumer that writes must do it in a new
 * transaction ({@code @Transactional(propagation = REQUIRES_NEW)}), the one of the sync being over.
 *
 * @param accountId account synchronized
 * @param syncRunId sync that wrote the transactions
 */
public record TransactionsSynchronized(UUID accountId, UUID syncRunId) {

    public TransactionsSynchronized {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(syncRunId, "syncRunId");
    }
}
