package com.barry.budgetmanagement.consultation;

import com.barry.budgetmanagement.transaction.TransactionStatus;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Optional filters of the transaction list; {@code null} means no filter.
 *
 * @param from          first booking date, included
 * @param to            last booking date, included
 * @param categoryId    only transactions of this category
 * @param uncategorized {@code true}: only transactions without category
 * @param status        only transactions with this status
 */
record TransactionFilter(LocalDate from, LocalDate to, UUID categoryId, Boolean uncategorized,
                         TransactionStatus status) {

    /**
     * @throws IllegalArgumentException if the filters contradict each other
     */
    TransactionFilter {
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("from is after to");
        }
        if (categoryId != null && Boolean.TRUE.equals(uncategorized)) {
            throw new IllegalArgumentException("categoryId and uncategorized=true exclude each other");
        }
    }
}
