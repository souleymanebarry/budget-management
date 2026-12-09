package com.barry.budgetmanagement.sync;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * "Refresh" button: synchronizes every account now. Answers hold the state of the syncs, no bank data.
 */
@RestController
class SyncController {

    private final SyncService service;

    SyncController(SyncService service) {
        this.service = service;
    }

    /**
     * Synchronizes every account and waits for the end.
     *
     * @return 200 with the state of each sync, or 409 if every account was already being synchronized
     */
    @PostMapping("/api/sync")
    ResponseEntity<SyncResponse> refresh() {
        SyncOutcome outcome = service.syncAll(SyncTrigger.MANUAL);
        SyncResponse body = new SyncResponse(outcome.runs().stream().map(RunView::of).toList(),
                outcome.alreadyRunning());
        return ResponseEntity.status(outcome.onlyAlreadyRunning() ? HttpStatus.CONFLICT : HttpStatus.OK).body(body);
    }

    /**
     * Answer of the refresh.
     *
     * @param runs           state of each sync that ran
     * @param alreadyRunning accounts skipped because a sync of them was already running
     */
    record SyncResponse(List<RunView> runs, int alreadyRunning) {
    }

    /**
     * State of one sync.
     *
     * @param id         sync id
     * @param status     outcome
     * @param startedAt  start
     * @param finishedAt end
     * @param fetched    transactions returned by the bank
     * @param inserted   new booked transactions
     * @param pending    pending and scheduled transactions, replaced at each sync
     * @param error      cause of a failure, without bank data
     */
    record RunView(UUID id, SyncStatus status, Instant startedAt, Instant finishedAt, int fetched, int inserted,
                   int pending, String error) {

        static RunView of(SyncRun run) {
            return new RunView(run.getId(), run.getStatus(), run.getStartedAt(), run.getFinishedAt(),
                    run.getFetchedCount(), run.getInsertedCount(), run.getReplacedPendingCount(),
                    run.getErrorMessage());
        }
    }
}
