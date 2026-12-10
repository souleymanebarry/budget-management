package com.barry.budgetmanagement.categorization;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CategoryRepository extends JpaRepository<Category, UUID> {

    /**
     * Every category by name, with its parent id: one query, no lazy loading.
     */
    @Query("""
            select new com.barry.budgetmanagement.categorization.CategorySummary(c.id, c.name, c.kind, p.id)
            from Category c left join c.parent p
            order by c.name
            """)
    List<CategorySummary> findAllSummaries();
}
