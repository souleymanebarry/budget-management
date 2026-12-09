package com.barry.budgetmanagement.sync;

import java.util.List;

/**
 * Result of a sync of every account.
 *
 * @param runs           state of each sync that ran
 * @param alreadyRunning accounts skipped because a sync of them was already running
 */
public record SyncOutcome(List<SyncRun> runs, int alreadyRunning) {

    public SyncOutcome {
        runs = List.copyOf(runs);
    }

    /**
     * Tells whether nothing ran because every account was already being synchronized.
     *
     * @return {@code true} if at least one account was skipped and none was synchronized
     */
    public boolean onlyAlreadyRunning() {
        return runs.isEmpty() && alreadyRunning > 0;
    }
}
