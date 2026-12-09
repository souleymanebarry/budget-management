package com.barry.budgetmanagement.categorization;

import com.barry.budgetmanagement.transaction.Direction;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.Set;

/**
 * Transaction field a rule condition applies to, with the operators and values it accepts.
 */
public enum RuleField {
    /**
     * Normalized label ({@link LabelNormalizer}); the condition value is normalized the same way.
     */
    LABEL(Set.of(RuleOperator.CONTAINS, RuleOperator.STARTS_WITH, RuleOperator.EQUALS)),
    /**
     * Operation type given by the bank adapter, e.g. {@code ACHAT CB}.
     */
    OPERATION_TYPE(Set.of(RuleOperator.EQUALS)),
    /**
     * {@link Direction} name: {@code DEBIT} or {@code CREDIT}.
     */
    DIRECTION(Set.of(RuleOperator.EQUALS)),
    /**
     * Amount, always positive: the sign is given by {@link #DIRECTION}.
     */
    AMOUNT(Set.of(RuleOperator.GREATER_OR_EQUAL, RuleOperator.LESS_OR_EQUAL));

    private final Set<RuleOperator> operators;

    RuleField(Set<RuleOperator> operators) {
        this.operators = operators;
    }

    /**
     * Refuses a condition that could never be evaluated, so that an invalid rule cannot exist. Messages never
     * hold the value: it may come from a real label.
     *
     * @throws IllegalArgumentException if the operator does not apply to this field, or the value is not one
     *                                  this field can be compared to
     */
    void check(RuleOperator operator, String value) {
        if (!operators.contains(operator)) {
            throw new IllegalArgumentException(this + " does not support " + operator + ", only " + operators);
        }
        switch (this) {
            case LABEL, OPERATION_TYPE -> {
                // A value without letters would match every label once normalized.
                if (LabelNormalizer.normalize(value).isEmpty()) {
                    throw new IllegalArgumentException(this + " value has no word left once normalized");
                }
            }
            case DIRECTION -> direction(value);
            case AMOUNT -> amount(value);
        }
    }

    static Direction direction(String value) {
        try {
            return Direction.valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("DIRECTION value is neither DEBIT nor CREDIT", e);
        }
    }

    static BigDecimal amount(String value) {
        BigDecimal amount;
        try {
            amount = new BigDecimal(value.strip());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("AMOUNT value is not a number", e);
        }
        if (amount.signum() < 0) {
            throw new IllegalArgumentException("AMOUNT value must be positive, the sign is given by DIRECTION");
        }
        return amount;
    }
}
