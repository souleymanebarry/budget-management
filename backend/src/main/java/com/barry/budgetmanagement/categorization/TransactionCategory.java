package com.barry.budgetmanagement.categorization;

import com.barry.budgetmanagement.transaction.BankTransaction;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;

/**
 * Category assigned to a transaction, stored apart from the bank data with its origin.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "transaction_category")
public class TransactionCategory {

    @Id
    private UUID transactionId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transaction_id")
    private BankTransaction transaction;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CategorizationOrigin origin;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rule_id")
    private Rule rule;

    @Column(name = "assigned_at", nullable = false)
    private Instant assignedAt;

    private TransactionCategory(@NonNull BankTransaction transaction, @NonNull Category category,
                                CategorizationOrigin origin, Rule rule, @NonNull Instant assignedAt) {
        this.transaction = transaction;
        this.category = category;
        this.origin = origin;
        this.rule = rule;
        this.assignedAt = assignedAt;
    }

    public static TransactionCategory byRule(@NonNull BankTransaction transaction, Rule rule, @NonNull Instant assignedAt) {
        return new TransactionCategory(transaction, rule.getCategory(), CategorizationOrigin.RULE, rule, assignedAt);
    }

    public static TransactionCategory manual(@NonNull BankTransaction transaction, @NonNull Category category, @NonNull Instant assignedAt) {
        return new TransactionCategory(transaction, category, CategorizationOrigin.MANUAL, null, assignedAt);
    }

    /**
     * Replaces the category by a manual one: kept when rules are replayed.
     */
    void correct(@NonNull Category category, @NonNull Instant assignedAt) {
        this.category = category;
        this.origin = CategorizationOrigin.MANUAL;
        this.rule = null;
        this.assignedAt = assignedAt;
    }
}
