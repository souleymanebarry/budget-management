package com.barry.budgetmanagement.categorization;

/**
 * A pending or scheduled transaction cannot be corrected by hand: it is deleted and reinserted at each sync,
 * the correction would be lost. It can be corrected once booked.
 */
public final class TransactionNotCorrectableException extends RuntimeException {

    TransactionNotCorrectableException(String message) {
        super(message);
    }
}
