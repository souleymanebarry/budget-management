package com.barry.budgetmanagement.categorization;

import com.barry.budgetmanagement.transaction.BankTransaction;
import com.barry.budgetmanagement.transaction.Direction;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * What the rules look at in a transaction, normalized once.
 *
 * @param label         normalized label ({@link LabelNormalizer})
 * @param operationType normalized operation type, empty when the bank gives none
 * @param direction     money in or out
 * @param amount        always positive
 */
record CategorizationInput(String label, String operationType, Direction direction, BigDecimal amount) {

    CategorizationInput {
        Objects.requireNonNull(label, "label");
        Objects.requireNonNull(operationType, "operationType");
        Objects.requireNonNull(direction, "direction");
        Objects.requireNonNull(amount, "amount");
    }

    static CategorizationInput of(BankTransaction transaction) {
        String operationType = transaction.getOperationType();
        return new CategorizationInput(LabelNormalizer.normalize(transaction.getLabel()),
                operationType == null ? "" : LabelNormalizer.normalize(operationType),
                transaction.getDirection(), transaction.getAmount());
    }
}
