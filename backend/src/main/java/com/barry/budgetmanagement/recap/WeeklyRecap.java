package com.barry.budgetmanagement.recap;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Spending of one week, internal transfers and income excluded. Amounts are net: debits minus refunds.
 *
 * @param week          the week
 * @param variable      everyday spending ({@code STANDARD} categories), uncategorized debits included
 * @param fixedCharges  rent, insurance, taxes... ({@code FIXED_CHARGE} categories)
 * @param subscriptions streaming, software... ({@code SUBSCRIPTION} categories)
 * @param uncategorized debits without category, already counted in {@code variable}
 * @param topCategory   variable category with the highest spending, or null if nothing was spent
 * @param total         sum of the three sections
 */
public record WeeklyRecap(RecapWeek week, Section variable, Section fixedCharges, Section subscriptions,
                          Uncategorized uncategorized, CategorySpending topCategory, BigDecimal total) {

    /**
     * One group of categories.
     *
     * @param total      sum of the categories, uncategorized debits included for the variable section
     * @param categories categories with a non-zero spending, highest first
     */
    public record Section(BigDecimal total, List<CategorySpending> categories) {
    }

    /**
     * Net spending of one category over the week.
     *
     * @param id     category id
     * @param name   category name
     * @param amount debits minus refunds; negative if refunds exceed spending
     */
    public record CategorySpending(UUID id, String name, BigDecimal amount) {
    }

    /**
     * Debits left without category: what remains to correct by hand.
     *
     * @param amount sum of the debits
     * @param count  number of debits
     */
    public record Uncategorized(BigDecimal amount, int count) {
    }
}
