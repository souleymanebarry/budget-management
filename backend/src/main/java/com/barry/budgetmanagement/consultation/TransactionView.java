package com.barry.budgetmanagement.consultation;

import com.barry.budgetmanagement.categorization.CategorizationOrigin;
import com.barry.budgetmanagement.categorization.CategoryKind;
import com.barry.budgetmanagement.categorization.TransactionCategory;
import com.barry.budgetmanagement.transaction.BankTransaction;
import com.barry.budgetmanagement.transaction.Direction;
import com.barry.budgetmanagement.transaction.TransactionStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A transaction as listed by the API, with its category. Never the raw bank payload.
 *
 * @param amount   always positive, the sign is given by {@code direction}
 * @param category {@code null} when the transaction has none
 */
record TransactionView(UUID id, UUID accountId, LocalDate bookingDate, Direction direction, BigDecimal amount,
                       String currency, String label, String operationType, TransactionStatus status,
                       CategoryView category) {

    static TransactionView of(BankTransaction transaction, TransactionCategory assignment) {
        return new TransactionView(transaction.getId(), transaction.getAccount().getId(),
                transaction.getBookingDate(), transaction.getDirection(), transaction.getAmount(),
                transaction.getCurrency(), transaction.getLabel(), transaction.getOperationType(),
                transaction.getStatus(), assignment == null ? null : CategoryView.of(assignment));
    }

    /**
     * @param origin set by a rule (replayable) or by hand
     */
    record CategoryView(UUID id, String name, CategoryKind kind, CategorizationOrigin origin) {

        static CategoryView of(TransactionCategory assignment) {
            return new CategoryView(assignment.getCategory().getId(), assignment.getCategory().getName(),
                    assignment.getCategory().getKind(), assignment.getOrigin());
        }
    }
}
