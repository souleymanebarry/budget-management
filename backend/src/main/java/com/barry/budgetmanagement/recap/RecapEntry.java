package com.barry.budgetmanagement.recap;

import com.barry.budgetmanagement.categorization.CategoryKind;
import com.barry.budgetmanagement.transaction.Direction;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.NonNull;

/**
 * A booked transaction of the week, reduced to what the recap needs.
 *
 * @param direction    money in or out
 * @param amount       always positive, the sign is given by {@code direction}
 * @param categoryId   assigned category, or null if not categorized
 * @param categoryName name of that category, or null
 * @param categoryKind kind of that category, or null
 */
record RecapEntry(@NonNull Direction direction, @NonNull BigDecimal amount, UUID categoryId, String categoryName,
                  CategoryKind categoryKind) {

    RecapEntry {
        if (amount.signum() < 0) {
            throw new IllegalArgumentException("amount must be positive, the sign is given by direction");
        }
        if ((categoryId == null) != (categoryKind == null) || (categoryId == null) != (categoryName == null)) {
            throw new IllegalArgumentException("category id, name and kind are all set or all null");
        }
    }

    boolean categorized() {
        return categoryId != null;
    }

    /**
     * Amount as spent: positive for a debit, negative for a credit (a refund lowers the spending of its category).
     */
    BigDecimal spent() {
        return direction == Direction.DEBIT ? amount : amount.negate();
    }
}
