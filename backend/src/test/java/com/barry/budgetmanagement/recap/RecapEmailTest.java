package com.barry.budgetmanagement.recap;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

/**
 * Plain-text email of the recap, with the real texts of messages.properties. Invented amounts only.
 */
class RecapEmailTest {

    private static final RecapWeek WEEK = RecapWeek.startingOn(LocalDate.of(2026, 12, 7));
    /**
     * Grouping separator of French numbers (narrow no-break space).
     */
    private static final char GROUPING = ' ';

    private final RecapEmail email = new RecapEmail(messages());

    @Test
    void subjectGivesTheWeekAndItsTotal() {
        assertThat(email.subject(recap())).isEqualTo("Récap de la semaine du 07/12/2026 au 13/12/2026 : 1"
                + GROUPING + "234,56 €");
    }

    @Test
    void bodyListsTotalTopCategoryAndEachSection() {
        assertThat(email.body(recap())).isEqualTo("""
                Semaine du 07/12/2026 au 13/12/2026

                Total dépensé : 1%1$s234,56 €
                Principale catégorie : Restaurants (55,00 €)

                Dépenses variables : 95,57 €
                  - Restaurants : 55,00 €
                  - Courses : 20,07 €
                  - Non catégorisé : 20,50 € (2 opérations, à catégoriser)
                Charges fixes : 1%1$s129,00 €
                  - Logement : 1%1$s129,00 €
                Abonnements : 9,99 €
                  - Abonnements : 9,99 €

                Virements internes et revenus exclus. Transactions comptabilisées uniquement.
                """.formatted(GROUPING));
    }

    @Test
    void emptyWeekSaysNothingWasSpent() {
        WeeklyRecap empty = WeeklyRecapCalculator.compute(WEEK, List.of());

        assertThat(email.body(empty)).contains("""
                Total dépensé : 0,00 €
                Aucune dépense variable cette semaine.

                Dépenses variables : 0,00 €
                Charges fixes : 0,00 €
                Abonnements : 0,00 €
                """).doesNotContain("Non catégorisé");
    }

    @Test
    void singleUncategorizedTransactionIsSingular() {
        WeeklyRecap recap = new WeeklyRecap(WEEK, section("5.00"), section("0"), section("0"),
                new WeeklyRecap.Uncategorized(new BigDecimal("5.00"), 1), null, new BigDecimal("5.00"));

        assertThat(email.body(recap)).contains("Non catégorisé : 5,00 € (1 opération, à catégoriser)");
    }

    private static WeeklyRecap recap() {
        WeeklyRecap.CategorySpending restaurants = spending("Restaurants", "55.00");
        return new WeeklyRecap(WEEK,
                new WeeklyRecap.Section(new BigDecimal("95.57"), List.of(restaurants, spending("Courses", "20.07"))),
                new WeeklyRecap.Section(new BigDecimal("1129.00"), List.of(spending("Logement", "1129.00"))),
                new WeeklyRecap.Section(new BigDecimal("9.99"), List.of(spending("Abonnements", "9.99"))),
                new WeeklyRecap.Uncategorized(new BigDecimal("20.50"), 2), restaurants, new BigDecimal("1234.56"));
    }

    private static WeeklyRecap.Section section(String total) {
        return new WeeklyRecap.Section(new BigDecimal(total), List.of());
    }

    private static WeeklyRecap.CategorySpending spending(String name, String amount) {
        return new WeeklyRecap.CategorySpending(UUID.randomUUID(), name, new BigDecimal(amount));
    }

    private static ResourceBundleMessageSource messages() {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasename("messages");
        messages.setDefaultEncoding("UTF-8");
        // Same settings as spring.messages in application.yaml.
        messages.setAlwaysUseMessageFormat(true);
        messages.setFallbackToSystemLocale(false);
        return messages;
    }
}
