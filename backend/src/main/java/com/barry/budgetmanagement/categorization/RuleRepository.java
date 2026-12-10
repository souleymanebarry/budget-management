package com.barry.budgetmanagement.categorization;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RuleRepository extends JpaRepository<Rule, UUID> {

    /**
     * Enabled rules in evaluation order: by priority, then oldest first so that the result never depends on
     * the database.
     */
    @EntityGraph(attributePaths = {"conditions", "category"})
    List<Rule> findByEnabledTrueOrderByPriorityAscCreatedAtAscIdAsc();

    /**
     * @return the priority of the rule evaluated first, empty when there is no rule
     */
    @Query("select min(r.priority) from Rule r")
    Optional<Integer> findLowestPriority();

    /**
     * Every rule, disabled ones included, in evaluation order.
     */
    @EntityGraph(attributePaths = {"conditions", "category"})
    List<Rule> findAllByOrderByPriorityAscCreatedAtAscIdAsc();
}
