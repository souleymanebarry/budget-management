package com.barry.budgetmanagement.consent;

/**
 * The redirect from the bank carries a {@code state} that was not issued here, was already used or has
 * expired: the consent is not completed.
 */
class InvalidConsentStateException extends RuntimeException {

    /**
     * Creates the exception.
     */
    InvalidConsentStateException() {
        super("Unknown, already used or expired consent state");
    }
}
