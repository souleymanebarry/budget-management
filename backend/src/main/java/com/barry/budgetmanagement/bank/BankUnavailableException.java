package com.barry.budgetmanagement.bank;

/**
 * Transient failure (timeout, 5xx, connector down): retry later, no data is lost.
 */
public final class BankUnavailableException extends BankAccessException {

    public BankUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
