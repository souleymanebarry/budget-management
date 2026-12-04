package com.barry.budgetmanagement.bank;

/**
 * Expected failure when reading bank data, whatever the provider. Each subtype calls for a
 * different reaction from the sync.
 */
public abstract sealed class BankAccessException extends RuntimeException
        permits BankRateLimitedException, BankConsentExpiredException, BankUnavailableException {

    protected BankAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
