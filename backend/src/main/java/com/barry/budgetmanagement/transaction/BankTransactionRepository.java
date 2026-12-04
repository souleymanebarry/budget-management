package com.barry.budgetmanagement.transaction;

import com.barry.budgetmanagement.account.Account;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface BankTransactionRepository extends JpaRepository<BankTransaction, UUID> {

    boolean existsByAccountAndStatusAndEntryReference(Account account, TransactionStatus status, String entryReference);

    List<BankTransaction> findByAccountAndStatusIn(Account account, Collection<TransactionStatus> statuses);

    /** Removes pending and scheduled transactions before reinserting those of the latest sync. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from BankTransaction t where t.account = :account and t.status in :statuses")
    int deleteByAccountAndStatusIn(Account account, Collection<TransactionStatus> statuses);
}
