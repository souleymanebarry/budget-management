package com.barry.budgetmanagement.categorization;

import com.barry.budgetmanagement.sync.TransactionsSynchronized;
import lombok.extern.log4j.Log4j2;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Categorizes the transactions of an account once its sync is committed. Pending and scheduled ones are
 * reinserted at each sync, so they are categorized again each time.
 */
@Log4j2
@Component
class CategorizeAfterSync {

    private final CategorizationService categorization;
    private final TransactionTemplate newTransaction;

    CategorizeAfterSync(CategorizationService categorization, PlatformTransactionManager transactionManager) {
        this.categorization = categorization;
        // The sync transaction is over: writing needs a new one.
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener
    void on(TransactionsSynchronized event) {
        try {
            Integer categorized = newTransaction.execute(status -> categorization.categorizeUncategorized(event.accountId()));
            log.info("Categorization after sync: {} transaction(s) categorized", categorized);
        } catch (RuntimeException e) {
            // The sync is committed and stays so; transactions left without category are retried at the next sync.
            log.error("Categorization after sync failed", e);
        }
    }
}
