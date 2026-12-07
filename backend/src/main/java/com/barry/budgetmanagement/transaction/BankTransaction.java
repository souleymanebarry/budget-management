package com.barry.budgetmanagement.transaction;

import com.barry.budgetmanagement.account.Account;
import com.barry.budgetmanagement.sync.SyncRun;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

/**
 * Transaction as received from the bank. Immutable: categorization is stored apart
 * (TransactionCategory), so that rules can be replayed without touching the bank data.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "bank_transaction")
public class BankTransaction {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false, updatable = false)
    private Account account;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private TransactionStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Direction direction;

    /**
     * Always positive, the sign is given by {@link #direction}.
     */
    @Column(nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, updatable = false, length = 3)
    private String currency;

    @Column(name = "booking_date", nullable = false, updatable = false)
    private LocalDate bookingDate;

    /**
     * Label lines as received, joined with a line feed.
     */
    @Column(name = "raw_label", nullable = false, updatable = false)
    private String rawLabel;

    /**
     * Label lines joined on one line, as computed by the bank adapter.
     */
    @Column(nullable = false, updatable = false)
    private String label;

    /**
     * Operation type when the bank gives or implies one (e.g. "ACHAT CB"), else null.
     */
    @Column(name = "operation_type", updatable = false)
    private String operationType;

    /**
     * Stable bank reference, present on booked transactions only.
     */
    @Column(name = "entry_reference", updatable = false)
    private String entryReference;

    /**
     * Bank payload as received, kept to recompute derived fields if an adapter changes.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_payload", updatable = false)
    private String rawPayload;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sync_run_id", updatable = false)
    private SyncRun syncRun;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Builder
    private BankTransaction(@NonNull Account account, @NonNull TransactionStatus status,
                            @NonNull Direction direction, @NonNull BigDecimal amount,
                            @NonNull String currency, @NonNull LocalDate bookingDate,
                            @NonNull String rawLabel, @NonNull String label, String operationType,
                            String entryReference, String rawPayload, SyncRun syncRun) {
        if (amount.signum() < 0) {
            throw new IllegalArgumentException("amount must be positive, the sign is given by direction");
        }
        if (status == TransactionStatus.BOOKED && entryReference == null) {
            throw new IllegalArgumentException("a booked transaction needs an entry reference");
        }
        this.account = account;
        this.status = status;
        this.direction = direction;
        this.amount = amount;
        this.currency = currency;
        this.bookingDate = bookingDate;
        this.rawLabel = rawLabel;
        this.label = label;
        this.operationType = operationType;
        this.entryReference = entryReference;
        this.rawPayload = rawPayload;
        this.syncRun = syncRun;
    }
}
