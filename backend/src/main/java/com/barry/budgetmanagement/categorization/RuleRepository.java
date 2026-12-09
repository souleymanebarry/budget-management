package com.barry.budgetmanagement.categorization;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RuleRepository extends JpaRepository<Rule, UUID> {

    /**
     * Enabled rules in evaluation order: by priority, then oldest first so that the result never depends on
     * the database.
     */
    @EntityGraph(attributePaths = {"conditions", "category"})
    List<Rule> findByEnabledTrueOrderByPriorityAscCreatedAtAscIdAsc();
}
