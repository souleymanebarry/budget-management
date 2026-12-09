package com.barry.budgetmanagement.sync;

import com.barry.budgetmanagement.account.Account;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import org.hibernate.annotations.UuidGenerator;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * State of one synchronization, kept whatever its outcome.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "sync_run")
public class SyncRun extends AbstractAggregateRoot<SyncRun> {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    private Account account;

    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_type", nullable = false)
    private SyncTrigger triggerType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SyncStatus status;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "error_message")
    private String errorMessage;

    @Column(name = "fetched_count", nullable = false)
    private int fetchedCount;

    @Column(name = "inserted_count", nullable = false)
    private int insertedCount;

    @Column(name = "replaced_pending_count", nullable = false)
    private int replacedPendingCount;

    /**
     * Optimistic locking: a concurrent update fails instead of silently overwriting.
     */
    @Version
    private long version;

    @Builder
    private SyncRun(Account account, @NonNull SyncTrigger triggerType, @NonNull Instant startedAt) {
        this.account = account;
        this.triggerType = triggerType;
        this.startedAt = startedAt;
        this.status = SyncStatus.RUNNING;
    }

    /**
     * Marks the sync as successful and registers {@link TransactionsSynchronized}, published when the run is
     * saved by its repository.
     *
     * @param finishedAt           end of the sync
     * @param fetchedCount         transactions returned by the bank
     * @param insertedCount        new booked transactions
     * @param replacedPendingCount pending and scheduled transactions reinserted
     */
    public void succeed(Instant finishedAt, int fetchedCount, int insertedCount, int replacedPendingCount) {
        if (account == null || id == null) {
            throw new IllegalStateException("Only a saved sync of an account can succeed");
        }
        this.status = SyncStatus.SUCCESS;
        this.finishedAt = finishedAt;
        this.fetchedCount = fetchedCount;
        this.insertedCount = insertedCount;
        this.replacedPendingCount = replacedPendingCount;
        registerEvent(new TransactionsSynchronized(account.getId(), id));
    }

    public void fail(SyncStatus status, Instant finishedAt, String errorMessage) {
        if (status != SyncStatus.FAILED && status != SyncStatus.RATE_LIMITED) {
            throw new IllegalArgumentException("Not a failure status: " + status);
        }
        this.status = status;
        this.finishedAt = finishedAt;
        this.errorMessage = errorMessage;
    }
}
