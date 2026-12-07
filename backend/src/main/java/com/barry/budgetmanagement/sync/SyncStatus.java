package com.barry.budgetmanagement.sync;

public enum SyncStatus {
    RUNNING,
    SUCCESS,
    FAILED,
    /**
     * HTTP 429: wait for the next sync, not a blocking error.
     */
    RATE_LIMITED
}
