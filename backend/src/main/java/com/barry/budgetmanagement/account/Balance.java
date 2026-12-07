package com.barry.budgetmanagement.account;

import com.barry.budgetmanagement.sync.SyncRun;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import org.hibernate.annotations.UuidGenerator;

/**
 * Balance read during a sync. The bank gives no date, so it is timestamped with the sync time.
 * The amount is signed (negative when overdrawn).
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "balance")
public class Balance {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    /**
     * ISO 20022 balance type (XPCD, CLBD...).
     */
    @Column(name = "balance_type", nullable = false)
    private String balanceType;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "observed_at", nullable = false)
    private Instant observedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sync_run_id")
    private SyncRun syncRun;

    @Builder
    private Balance(@NonNull Account account, @NonNull String balanceType, @NonNull BigDecimal amount, @NonNull String currency,
                    @NonNull Instant observedAt, SyncRun syncRun) {
        this.account = account;
        this.balanceType = balanceType;
        this.amount = amount;
        this.currency = currency;
        this.observedAt = observedAt;
        this.syncRun = syncRun;
    }
}
