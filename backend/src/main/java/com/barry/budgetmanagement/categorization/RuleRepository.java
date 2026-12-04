package com.barry.budgetmanagement.categorization;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RuleRepository extends JpaRepository<Rule, UUID> {

    @EntityGraph(attributePaths = {"conditions", "category"})
    List<Rule> findByEnabledTrueOrderByPriorityAsc();
}
