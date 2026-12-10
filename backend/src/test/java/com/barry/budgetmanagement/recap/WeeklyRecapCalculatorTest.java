package com.barry.budgetmanagement.recap;

import static com.barry.budgetmanagement.transaction.Direction.CREDIT;
import static com.barry.budgetmanagement.transaction.Direction.DEBIT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.barry.budgetmanagement.categorization.CategoryKind;
import com.barry.budgetmanagement.recap.WeeklyRecap.CategorySpending;
import com.barry.budgetmanagement.transaction.Direction;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Invented categories and amounts only.
 */
class WeeklyRecapCalculatorTest {

    private static final RecapWeek WEEK = RecapWeek.startingOn(LocalDate.of(2026, 12, 7));

    private static final Category GROCERIES = new Category("Courses", CategoryKind.STANDARD);
    private static final Category RESTAURANTS = new Category("Restaurants", CategoryKind.STANDARD);
    private static final Category HOUSING = new Category("Logement", CategoryKind.FIXED_CHARGE);
    private static final Category STREAMING = new Category("Abonnements", CategoryKind.SUBSCRIPTION);
    private static final Category TRANSFERS = new Category("Virements internes", CategoryKind.INTERNAL_TRANSFER);
    private static final Category INCOME = new Category("Revenus", CategoryKind.INCOME);

    @Test
    void emptyWeekHasNothingSpent() {
        WeeklyRecap recap = WeeklyRecapCalculator.compute(WEEK, List.of());

        assertThat(recap.week()).isEqualTo(WEEK);
        assertThat(recap.total()).isEqualByComparingTo("0");
        assertThat(recap.variable().categories()).isEmpty();
        assertThat(recap.fixedCharges().total()).isEqualByComparingTo("0");
        assertThat(recap.subscriptions().total()).isEqualByComparingTo("0");
        assertThat(recap.uncategorized().count()).isZero();
        assertThat(recap.topCategory()).isNull();
    }

    @Test
    void splitsVariableSpendingFixedChargesAndSubscriptions() {
        WeeklyRecap recap = WeeklyRecapCalculator.compute(WEEK, List.of(
                GROCERIES.entry(DEBIT, "42.10"),
                GROCERIES.entry(DEBIT, "7.90"),
                RESTAURANTS.entry(DEBIT, "23.00"),
                HOUSING.entry(DEBIT, "650.00"),
                STREAMING.entry(DEBIT, "9.99")));

        assertThat(recap.variable().total()).isEqualByComparingTo("73.00");
        assertThat(recap.variable().categories()).extracting(CategorySpending::name, CategorySpending::amount)
                .containsExactly(
                        tuple("Courses", new BigDecimal("50.00")),
                        tuple("Restaurants", new BigDecimal("23.00")));
        assertThat(recap.fixedCharges().total()).isEqualByComparingTo("650.00");
        assertThat(recap.fixedCharges().categories()).extracting(CategorySpending::name).containsExactly("Logement");
        assertThat(recap.subscriptions().total()).isEqualByComparingTo("9.99");
        assertThat(recap.total()).isEqualByComparingTo("732.99");
    }

    @Test
    void excludesInternalTransfersAndIncome() {
        WeeklyRecap recap = WeeklyRecapCalculator.compute(WEEK, List.of(
                GROCERIES.entry(DEBIT, "30.00"),
                TRANSFERS.entry(DEBIT, "500.00"),
                TRANSFERS.entry(CREDIT, "200.00"),
                INCOME.entry(CREDIT, "1800.00")));

        assertThat(recap.total()).isEqualByComparingTo("30.00");
        assertThat(recap.variable().categories()).extracting(CategorySpending::name).containsExactly("Courses");
    }

    @Test
    void refundsLowerTheSpendingOfTheirCategory() {
        WeeklyRecap recap = WeeklyRecapCalculator.compute(WEEK, List.of(
                GROCERIES.entry(DEBIT, "80.00"),
                GROCERIES.entry(CREDIT, "15.50")));

        assertThat(recap.variable().categories()).singleElement()
                .extracting(CategorySpending::amount).isEqualTo(new BigDecimal("64.50"));
        assertThat(recap.total()).isEqualByComparingTo("64.50");
    }

    @Test
    void keepsACategoryWhoseRefundsExceedItsSpendingButNeverAsTopCategory() {
        WeeklyRecap recap = WeeklyRecapCalculator.compute(WEEK, List.of(
                RESTAURANTS.entry(DEBIT, "10.00"),
                RESTAURANTS.entry(CREDIT, "25.00")));

        assertThat(recap.variable().categories()).singleElement()
                .extracting(CategorySpending::amount).isEqualTo(new BigDecimal("-15.00"));
        assertThat(recap.variable().total()).isEqualByComparingTo("-15.00");
        assertThat(recap.topCategory()).isNull();
    }

    @Test
    void dropsACategoryWhoseRefundsCancelItsSpending() {
        WeeklyRecap recap = WeeklyRecapCalculator.compute(WEEK, List.of(
                RESTAURANTS.entry(DEBIT, "18.00"),
                RESTAURANTS.entry(CREDIT, "18.00")));

        assertThat(recap.variable().categories()).isEmpty();
    }

    @Test
    void topCategoryIsTheHighestVariableSpendingNotAFixedCharge() {
        WeeklyRecap recap = WeeklyRecapCalculator.compute(WEEK, List.of(
                GROCERIES.entry(DEBIT, "40.00"),
                RESTAURANTS.entry(DEBIT, "55.00"),
                HOUSING.entry(DEBIT, "650.00")));

        assertThat(recap.topCategory()).isEqualTo(
                new CategorySpending(RESTAURANTS.id, "Restaurants", new BigDecimal("55.00")));
    }

    @Test
    void tiedCategoriesAreOrderedByName() {
        WeeklyRecap recap = WeeklyRecapCalculator.compute(WEEK, List.of(
                RESTAURANTS.entry(DEBIT, "20.00"),
                GROCERIES.entry(DEBIT, "20.00")));

        assertThat(recap.variable().categories()).extracting(CategorySpending::name)
                .containsExactly("Courses", "Restaurants");
        assertThat(recap.topCategory().name()).isEqualTo("Courses");
    }

    @Test
    void uncategorizedDebitsCountAsVariableSpendingAndAreReportedApart() {
        WeeklyRecap recap = WeeklyRecapCalculator.compute(WEEK, List.of(
                GROCERIES.entry(DEBIT, "30.00"),
                uncategorized(DEBIT, "12.00"),
                uncategorized(DEBIT, "8.50"),
                uncategorized(CREDIT, "100.00")));

        assertThat(recap.uncategorized().amount()).isEqualByComparingTo("20.50");
        assertThat(recap.uncategorized().count()).isEqualTo(2);
        assertThat(recap.variable().total()).isEqualByComparingTo("50.50");
        assertThat(recap.variable().categories()).extracting(CategorySpending::name).containsExactly("Courses");
        assertThat(recap.total()).isEqualByComparingTo("50.50");
    }

    @Test
    void uncategorizedDebitsAreNeverTheTopCategory() {
        WeeklyRecap recap = WeeklyRecapCalculator.compute(WEEK, List.of(
                GROCERIES.entry(DEBIT, "5.00"),
                uncategorized(DEBIT, "90.00")));

        assertThat(recap.topCategory().name()).isEqualTo("Courses");
    }

    private static RecapEntry uncategorized(Direction direction, String amount) {
        return new RecapEntry(direction, new BigDecimal(amount), null, null, null);
    }

    private record Category(UUID id, String name, CategoryKind kind) {

        Category(String name, CategoryKind kind) {
            this(UUID.randomUUID(), name, kind);
        }

        RecapEntry entry(Direction direction, String amount) {
            return new RecapEntry(direction, new BigDecimal(amount), id, name, kind);
        }
    }
}
