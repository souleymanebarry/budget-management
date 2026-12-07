package com.barry.budgetmanagement.bank.enablebanking;

/**
 * Error returned by Enable Banking that is neither a rate limit, an expired consent nor an outage:
 * usually a wrong request. The message holds the operation, the HTTP status and the error code only,
 * never bank data or identifiers.
 */
class EnableBankingApiException extends RuntimeException {

    /**
     * Error code of a period that starts more than 90 days ago.
     */
    static final String WRONG_TRANSACTIONS_PERIOD = "WRONG_TRANSACTIONS_PERIOD";

    private final int status;
    private final String errorCode;

    /**
     * Creates the exception.
     *
     * @param operation method and path template of the call, without identifiers
     * @param status    HTTP status
     * @param errorCode text code of the error body, or {@code null}
     * @param cause     the HTTP client exception
     */
    EnableBankingApiException(String operation, int status, String errorCode, Throwable cause) {
        super("Enable Banking " + operation + " failed: HTTP " + status
                + (errorCode == null ? "" : " " + errorCode), cause);
        this.status = status;
        this.errorCode = errorCode;
    }

    /**
     * Returns the HTTP status of the error.
     *
     * @return the status code, e.g. 422
     */
    int status() {
        return status;
    }

    /**
     * Returns the text code of the error body.
     *
     * @return the code ({@code WRONG_TRANSACTIONS_PERIOD}…), or {@code null} if the body has none
     */
    String errorCode() {
        return errorCode;
    }

    /**
     * Tells whether the requested period starts before the oldest date the bank serves (90 days).
     *
     * @return {@code true} for the {@code WRONG_TRANSACTIONS_PERIOD} error
     */
    boolean isWrongTransactionsPeriod() {
        return WRONG_TRANSACTIONS_PERIOD.equals(errorCode);
    }
}
