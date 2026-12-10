package com.barry.budgetmanagement.recap;

import com.barry.budgetmanagement.categorization.CategoryKind;
import com.barry.budgetmanagement.transaction.Direction;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.NonNull;

/**
 * Computes the weekly recap from the booked transactions of the week. No database access: the entries are
 * read beforehand.
 */
final class WeeklyRecapCalculator {

    private static final Comparator<WeeklyRecap.CategorySpending> HIGHEST_FIRST =
            Comparator.comparing(WeeklyRecap.CategorySpending::amount).reversed()
                    .thenComparing(WeeklyRecap.CategorySpending::name);

    private WeeklyRecapCalculator() {
    }

    /**
     * Computes the recap.
     * <ul>
     *     <li>Categories excluded from spending (internal transfers, income) are ignored.</li>
     *     <li>Each category is net: debits minus credits, refunds staying in the category of the purchase.</li>
     *     <li>Uncategorized debits count as variable spending; uncategorized credits are ignored, as they are
     *     as likely income as refunds.</li>
     * </ul>
     *
     * @param week    the week
     * @param entries the booked transactions of the week
     * @return the recap
     */
    static WeeklyRecap compute(@NonNull RecapWeek week, @NonNull Collection<RecapEntry> entries) {
        Map<UUID, Accumulator> byCategory = new LinkedHashMap<>();
        BigDecimal uncategorizedAmount = BigDecimal.ZERO;
        int uncategorizedCount = 0;
        for (RecapEntry entry : entries) {
            if (!entry.categorized()) {
                if (entry.direction() == Direction.DEBIT) {
                    uncategorizedAmount = uncategorizedAmount.add(entry.amount());
                    uncategorizedCount++;
                }
            } else if (entry.categoryKind().countsAsSpending()) {
                byCategory.computeIfAbsent(entry.categoryId(),
                                id -> new Accumulator(id, entry.categoryName(), entry.categoryKind()))
                        .add(entry.spent());
            }
        }

        List<WeeklyRecap.CategorySpending> variableCategories = categoriesOf(byCategory, CategoryKind.STANDARD);
        WeeklyRecap.Section variable = new WeeklyRecap.Section(
                sum(variableCategories).add(uncategorizedAmount), variableCategories);
        WeeklyRecap.Section fixedCharges = sectionOf(byCategory, CategoryKind.FIXED_CHARGE);
        WeeklyRecap.Section subscriptions = sectionOf(byCategory, CategoryKind.SUBSCRIPTION);
        WeeklyRecap.CategorySpending topCategory = variableCategories.stream()
                .filter(category -> category.amount().signum() > 0)
                .findFirst()
                .orElse(null);
        BigDecimal total = variable.total().add(fixedCharges.total()).add(subscriptions.total());
        return new WeeklyRecap(week, variable, fixedCharges, subscriptions,
                new WeeklyRecap.Uncategorized(uncategorizedAmount, uncategorizedCount), topCategory, total);
    }

    private static WeeklyRecap.Section sectionOf(Map<UUID, Accumulator> byCategory, CategoryKind kind) {
        List<WeeklyRecap.CategorySpending> categories = categoriesOf(byCategory, kind);
        return new WeeklyRecap.Section(sum(categories), categories);
    }

    private static List<WeeklyRecap.CategorySpending> categoriesOf(Map<UUID, Accumulator> byCategory,
                                                                   CategoryKind kind) {
        return byCategory.values().stream()
                .filter(accumulator -> accumulator.kind == kind)
                .map(Accumulator::toSpending)
                .filter(category -> category.amount().signum() != 0)
                .sorted(HIGHEST_FIRST)
                .toList();
    }

    private static BigDecimal sum(List<WeeklyRecap.CategorySpending> categories) {
        return categories.stream().map(WeeklyRecap.CategorySpending::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static final class Accumulator {

        private final UUID id;
        private final String name;
        private final CategoryKind kind;
        private BigDecimal amount = BigDecimal.ZERO;

        private Accumulator(UUID id, String name, CategoryKind kind) {
            this.id = id;
            this.name = name;
            this.kind = kind;
        }

        private void add(BigDecimal spent) {
            amount = amount.add(spent);
        }

        private WeeklyRecap.CategorySpending toSpending() {
            return new WeeklyRecap.CategorySpending(id, name, amount);
        }
    }
}
