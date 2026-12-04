package com.barry.budgetmanagement.categorization;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface TransactionCategoryRepository extends JpaRepository<TransactionCategory, UUID> {

    /** Before replaying the rules: manual corrections are kept. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from TransactionCategory c where c.origin = com.barry.budgetmanagement.categorization.CategorizationOrigin.RULE")
    int deleteAllAssignedByRules();
}
