package com.barry.budgetmanagement.transaction;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.query.NativeQuery;
import org.springframework.transaction.annotation.Transactional;

/**
 * Native implementation of {@link BookedTransactionInserter}, picked up by Spring Data as a fragment of
 * {@link BankTransactionRepository}. Joins the caller's transaction, like {@code save}, or opens one.
 */
class BookedTransactionInserterImpl implements BookedTransactionInserter {

    // uuidv7(): same kind of id as the one Hibernate generates for the entity (PostgreSQL 18+).
    // now(): start of the transaction, like the creation timestamp of the other rows of the sync.
    private static final String INSERT = """
            INSERT INTO bank_transaction (id, account_id, status, direction, amount, currency, booking_date,
                                          raw_label, label, operation_type, entry_reference, raw_payload,
                                          sync_run_id, created_at)
            VALUES (uuidv7(), :accountId, 'BOOKED', :direction, :amount, :currency, :bookingDate,
                    :rawLabel, :label, :operationType, :entryReference, CAST(:rawPayload AS jsonb),
                    :syncRunId, now())
            ON CONFLICT (account_id, entry_reference) WHERE status = 'BOOKED' DO NOTHING
            """;

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * Creates the inserter (instantiated by Spring Data).
     */
    BookedTransactionInserterImpl() {
    }

    @Override
    @Transactional
    public boolean insertIfAbsent(BankTransaction transaction) {
        if (transaction.getStatus() != TransactionStatus.BOOKED) {
            throw new IllegalArgumentException("Not a booked transaction: " + transaction.getStatus());
        }
        return insertQuery(transaction).executeUpdate() == 1;
    }

    /**
     * Binds the columns of the transaction to {@link #INSERT}. Parameters are typed: PostgreSQL cannot infer
     * the type of a null one.
     */
    private NativeQuery<?> insertQuery(BankTransaction transaction) {
        UUID syncRunId = transaction.getSyncRun() == null ? null : transaction.getSyncRun().getId();
        // unwrap(NativeQuery.class) gives a raw type: typed as NativeQuery<?> so that the calls are checked.
        NativeQuery<?> query = entityManager.createNativeQuery(INSERT).unwrap(NativeQuery.class);
        return query
                .setParameter("accountId", transaction.getAccount().getId(), UUID.class)
                .setParameter("direction", transaction.getDirection().name(), String.class)
                .setParameter("amount", transaction.getAmount(), BigDecimal.class)
                .setParameter("currency", transaction.getCurrency(), String.class)
                .setParameter("bookingDate", transaction.getBookingDate(), LocalDate.class)
                .setParameter("rawLabel", transaction.getRawLabel(), String.class)
                .setParameter("label", transaction.getLabel(), String.class)
                .setParameter("operationType", transaction.getOperationType(), String.class)
                .setParameter("entryReference", transaction.getEntryReference(), String.class)
                .setParameter("rawPayload", transaction.getRawPayload(), String.class)
                .setParameter("syncRunId", syncRunId, UUID.class);
    }
}
