package com.barry.budgetmanagement.recap;

import com.barry.budgetmanagement.transaction.BankTransaction;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Reads the transactions of a recap, with their category, in a single query.
 */
interface RecapEntryRepository extends Repository<BankTransaction, UUID> {

    /**
     * Returns the booked transactions of the period, every account included. Pending and scheduled ones are
     * left out: they are not final.
     *
     * @param from first booking date, included
     * @param to   last booking date, included
     * @return the entries, with a null category for uncategorized transactions
     */
    @Query("""
            select new com.barry.budgetmanagement.recap.RecapEntry(t.direction, t.amount, c.id, c.name, c.kind)
            from BankTransaction t
            left join TransactionCategory tc on tc.transaction = t
            left join tc.category c
            where t.status = com.barry.budgetmanagement.transaction.TransactionStatus.BOOKED
              and t.bookingDate between :from and :to
            """)
    List<RecapEntry> findBooked(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
