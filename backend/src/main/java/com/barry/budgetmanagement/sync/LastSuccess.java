package com.barry.budgetmanagement.sync;

import java.time.Instant;
import java.util.UUID;

/**
 * End of the last successful sync of an account: tells whether its data is up to date.
 */
public record LastSuccess(UUID accountId, Instant finishedAt) {
}
