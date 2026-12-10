package com.barry.budgetmanagement.consultation;

import com.barry.budgetmanagement.categorization.TransactionCategory;
import com.barry.budgetmanagement.transaction.BankTransaction;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;

/**
 * Turns a {@link TransactionFilter} into a JPA query: each filter is added only when set, so PostgreSQL never
 * has to type a null parameter.
 */
final class TransactionSpecifications {

    private TransactionSpecifications() {
    }

    static Specification<BankTransaction> of(TransactionFilter filter) {
        return (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (filter.from() != null) {
                predicates.add(builder.greaterThanOrEqualTo(root.get("bookingDate"), filter.from()));
            }
            if (filter.to() != null) {
                predicates.add(builder.lessThanOrEqualTo(root.get("bookingDate"), filter.to()));
            }
            if (filter.status() != null) {
                predicates.add(builder.equal(root.get("status"), filter.status()));
            }
            if (filter.categoryId() != null) {
                Subquery<Integer> assigned = query.subquery(Integer.class);
                Root<TransactionCategory> assignment = assigned.from(TransactionCategory.class);
                predicates.add(builder.exists(assigned.select(builder.literal(1)).where(
                        builder.equal(assignment.get("transaction"), root),
                        builder.equal(assignment.get("category").get("id"), filter.categoryId()))));
            }
            if (Boolean.TRUE.equals(filter.uncategorized())) {
                Subquery<Integer> assigned = query.subquery(Integer.class);
                Root<TransactionCategory> assignment = assigned.from(TransactionCategory.class);
                predicates.add(builder.not(builder.exists(assigned.select(builder.literal(1))
                        .where(builder.equal(assignment.get("transaction"), root)))));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }
}
