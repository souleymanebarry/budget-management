package com.barry.budgetmanagement.transaction;

/**
 * Inserts booked transactions without duplicates, in one statement.
 */
public interface BookedTransactionInserter {

    /**
     * Inserts a booked transaction unless its {@code entry_reference} is already stored for the account.
     *
     * <p>Relies on the unique partial index {@code (account_id, entry_reference) WHERE status = 'BOOKED'}
     * ({@code INSERT ... ON CONFLICT DO NOTHING}): unlike a check followed by an insert, two concurrent syncs
     * cannot both insert the same transaction.
     *
     * @param transaction a booked transaction, not yet saved
     * @return {@code true} if inserted, {@code false} if it was already stored
     * @throws org.springframework.dao.InvalidDataAccessApiUsageException if the transaction is not booked
     */
    boolean insertIfAbsent(BankTransaction transaction);
}
