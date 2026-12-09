package com.barry.budgetmanagement.sync;

import lombok.extern.log4j.Log4j2;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs the automatic sync on the {@code sync.cron} schedule (about every 6 hours).
 */
@Log4j2
@Component
class SyncScheduler {

    private final SyncService service;

    /**
     * Creates the scheduler.
     *
     * @param service the sync
     */
    SyncScheduler(SyncService service) {
        this.service = service;
    }

    /**
     * Synchronizes every account. Failures are recorded per sync: nothing is thrown for a bank error.
     */
    @Scheduled(cron = "${sync.cron}", zone = "Europe/Paris")
    void syncAll() {
        SyncOutcome outcome = service.syncAll(SyncTrigger.SCHEDULED);
        log.info("Scheduled sync: {} run(s), {} account(s) already being synchronized",
                outcome.runs().size(), outcome.alreadyRunning());
    }
}
