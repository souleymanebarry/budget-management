package com.barry.budgetmanagement.bank;

/**
 * The provider answered but refused the request, e.g. an authorization code that is expired or already
 * used. Retrying the same request will not help: the user must start again. The message holds no bank data.
 */
public final class BankRejectedException extends RuntimeException {

    public BankRejectedException(String message, Throwable cause) {
        super(message, cause);
    }
}
