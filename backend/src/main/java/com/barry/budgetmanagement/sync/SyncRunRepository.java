package com.barry.budgetmanagement.sync;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SyncRunRepository extends JpaRepository<SyncRun, UUID> {

    /** Last successful sync, used by the "no sync for 24 h" alert. */
    Optional<SyncRun> findFirstByStatusOrderByStartedAtDesc(SyncStatus status);
}
