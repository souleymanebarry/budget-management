package com.barry.budgetmanagement.categorization;

import java.util.UUID;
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
}
