package com.barry.budgetmanagement.sync;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SyncRunRepository extends JpaRepository<SyncRun, UUID> {

    /**
     * Finds the latest sync with a given status, e.g. the last successful one for the "no sync for 24 h" alert.
     *
     * @param status status of the sync
     * @return the most recently started sync with that status, if any
     */
    Optional<SyncRun> findFirstByStatusOrderByStartedAtDesc(SyncStatus status);
}
