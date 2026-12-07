package com.barry.budgetmanagement.bank;

/**
 * Consent expired or revoked: no sync is possible until it is renewed; alert the user.
 */
public final class BankConsentExpiredException extends BankAccessException {

    public BankConsentExpiredException(String message, Throwable cause) {
        super(message, cause);
    }
}
