package com.barry.budgetmanagement.categorization;

import com.barry.budgetmanagement.transaction.BankTransaction;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface TransactionCategoryRepository extends JpaRepository<TransactionCategory, UUID> {

    /**
     * Deletes the categories assigned by rules, before replaying the rules. Manual corrections are kept.
     *
     * @return the number of deleted assignments
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from TransactionCategory c where c.origin = com.barry.budgetmanagement.categorization.CategorizationOrigin.RULE")
    int deleteAllAssignedByRules();

    /**
     * Transactions of an account that have no category yet, rule or manual.
     */
    @Query("""
            select t from BankTransaction t
            where t.account.id = :accountId
              and not exists (select 1 from TransactionCategory c where c.transaction = t)
            """)
    List<BankTransaction> findUncategorized(UUID accountId);

    /**
     * Deletes the categories assigned by a rule, before deleting the rule.
     *
     * @return the number of deleted assignments
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from TransactionCategory c where c.rule.id = :ruleId")
    int deleteAllAssignedBy(UUID ruleId);

    /**
     * Categories of the given transactions, category loaded: one query for a whole page.
     */
    @EntityGraph(attributePaths = "category")
    List<TransactionCategory> findByTransactionIdIn(Collection<UUID> transactionIds);
}
