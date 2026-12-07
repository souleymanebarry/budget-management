package com.barry.budgetmanagement.transaction;

/**
 * Bank-independent status. Each adapter maps its own codes (BOOK, PDNG, OTHR...) to these.
 */
public enum TransactionStatus {
    /**
     * Final, with a stable entry reference. Deduplicated by that reference.
     */
    BOOKED,
    /**
     * Not final, no reference: deleted and reinserted at each sync.
     */
    PENDING,
    /**
     * Planned in the future, no reference: deleted and reinserted at each sync.
     */
    SCHEDULED
}
