package com.barry.budgetmanagement.bank;

/**
 * Too many requests (HTTP 429): wait for the next scheduled sync, not a blocking error.
 */
public final class BankRateLimitedException extends BankAccessException {

    public BankRateLimitedException(String message, Throwable cause) {
        super(message, cause);
    }
}
