package com.barry.budgetmanagement.categorization;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

/**
 * Categorization rule: when all its conditions match, the transaction gets its category.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "rule")
public class Rule {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false)
    private String name;

    /**
     * Lowest value is evaluated first.
     */
    @Column(nullable = false)
    private int priority;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(nullable = false)
    private boolean enabled;

    @OneToMany(mappedBy = "rule", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<RuleCondition> conditions = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * Optimistic locking: a concurrent update fails instead of silently overwriting.
     */
    @Version
    private long version;

    @Builder
    private Rule(@NonNull String name, int priority, @NonNull Category category) {
        this.name = name;
        this.priority = priority;
        this.category = category;
        this.enabled = true;
    }

    /**
     * Adds a condition, all of them having to match.
     *
     * @throws IllegalArgumentException if the operator does not apply to the field or the value is invalid
     *                                  (see {@link RuleField})
     */
    public Rule addCondition(RuleField field, RuleOperator operator, String value) {
        conditions.add(new RuleCondition(this, field, operator, value));
        return this;
    }

    public void clearConditions() {
        conditions.clear();
    }

    public void enable() { this.enabled = true; }
    public void disable() { this.enabled = false; }

    public List<RuleCondition> getConditions() { return Collections.unmodifiableList(conditions); }
}
