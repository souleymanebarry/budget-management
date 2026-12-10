package com.barry.budgetmanagement.sync;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SyncRunRepository extends JpaRepository<SyncRun, UUID> {

    /**
     * Finds the latest sync with a given status, e.g. the last successful one for the "no sync for 24 h" alert.
     *
     * @param status status of the sync
     * @return the most recently started sync with that status, if any
     */
    Optional<SyncRun> findFirstByStatusOrderByStartedAtDesc(SyncStatus status);

    /**
     * The 20 latest syncs, most recent first.
     */
    List<SyncRun> findTop20ByOrderByStartedAtDesc();

    /**
     * End of the last successful sync of each account that had one.
     */
    @Query("""
            select new com.barry.budgetmanagement.sync.LastSuccess(r.account.id, max(r.finishedAt))
            from SyncRun r
            where r.status = com.barry.budgetmanagement.sync.SyncStatus.SUCCESS
            group by r.account.id
            """)
    List<LastSuccess> findLastSuccessPerAccount();
}
