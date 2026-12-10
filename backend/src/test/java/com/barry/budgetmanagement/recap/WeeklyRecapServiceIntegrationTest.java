package com.barry.budgetmanagement.recap;

import static org.assertj.core.api.Assertions.assertThat;

import com.barry.budgetmanagement.TestcontainersConfiguration;
import com.barry.budgetmanagement.account.Account;
import com.barry.budgetmanagement.account.AccountRepository;
import com.barry.budgetmanagement.account.BankProvider;
import com.barry.budgetmanagement.categorization.Category;
import com.barry.budgetmanagement.categorization.CategoryKind;
import com.barry.budgetmanagement.categorization.CategoryRepository;
import com.barry.budgetmanagement.categorization.TransactionCategory;
import com.barry.budgetmanagement.categorization.TransactionCategoryRepository;
import com.barry.budgetmanagement.recap.WeeklyRecap.CategorySpending;
import com.barry.budgetmanagement.transaction.BankTransaction;
import com.barry.budgetmanagement.transaction.BankTransactionRepository;
import com.barry.budgetmanagement.transaction.Direction;
import com.barry.budgetmanagement.transaction.TransactionStatus;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Reading of the recap entries against PostgreSQL: period, status, category join. All data is invented.
 */
@DataJpaTest
@Import({TestcontainersConfiguration.class, WeeklyRecapService.class,
        WeeklyRecapServiceIntegrationTest.FixedClock.class})
@ActiveProfiles("test")
class WeeklyRecapServiceIntegrationTest {

    /**
     * Wednesday 2030-03-13: the previous week runs from Monday 2030-03-04 to Sunday 2030-03-10.
     */
    private static final Instant NOW = Instant.parse("2030-03-13T10:00:00Z");

    @Autowired
    WeeklyRecapService recaps;
    @Autowired
    AccountRepository accounts;
    @Autowired
    BankTransactionRepository transactions;
    @Autowired
    CategoryRepository categories;
    @Autowired
    TransactionCategoryRepository assignments;

    private Account account;
    private Category groceries;
    private Category housing;
    private Category transfers;
    private int nextReference;

    @BeforeEach
    void setUp() {
        account = accounts.save(Account.builder().provider(BankProvider.ENABLE_BANKING)
                .externalAccountKey("fake-hash").currency("EUR").build());
        groceries = categories.save(Category.builder().name("Fake groceries").kind(CategoryKind.STANDARD).build());
        housing = categories.save(Category.builder().name("Fake housing").kind(CategoryKind.FIXED_CHARGE).build());
        transfers = categories.save(Category.builder().name("Fake transfers")
                .kind(CategoryKind.INTERNAL_TRANSFER).build());
    }

    @Test
    void previousWeekSumsTheBookedTransactionsFromMondayToSundayIncluded() {
        categorized(booked("2030-03-04", Direction.DEBIT, "20.00"), groceries);
        categorized(booked("2030-03-10", Direction.DEBIT, "15.00"), groceries);
        categorized(booked("2030-03-10", Direction.CREDIT, "5.00"), groceries);
        // Outside the week, on both sides.
        categorized(booked("2030-03-03", Direction.DEBIT, "99.00"), groceries);
        categorized(booked("2030-03-11", Direction.DEBIT, "99.00"), groceries);

        WeeklyRecap recap = recaps.previousWeek();

        assertThat(recap.week()).isEqualTo(RecapWeek.startingOn(LocalDate.parse("2030-03-04")));
        assertThat(recap.variable().categories()).containsExactly(
                new CategorySpending(groceries.getId(), "Fake groceries", new BigDecimal("30.00")));
    }

    @Test
    void leavesPendingAndScheduledTransactionsOut() {
        categorized(booked("2030-03-05", Direction.DEBIT, "10.00"), groceries);
        transactions.save(transaction("2030-03-05", Direction.DEBIT, "40.00").status(TransactionStatus.PENDING)
                .entryReference(null).build());
        transactions.save(transaction("2030-03-06", Direction.DEBIT, "60.00").status(TransactionStatus.SCHEDULED)
                .entryReference(null).build());

        WeeklyRecap recap = recaps.of(RecapWeek.startingOn(LocalDate.parse("2030-03-04")));

        assertThat(recap.total()).isEqualByComparingTo("10.00");
        assertThat(recap.uncategorized().count()).isZero();
    }

    @Test
    void readsCategoryKindsAndUncategorizedTransactions() {
        categorized(booked("2030-03-05", Direction.DEBIT, "650.00"), housing);
        categorized(booked("2030-03-05", Direction.DEBIT, "300.00"), transfers);
        booked("2030-03-06", Direction.DEBIT, "12.50");

        WeeklyRecap recap = recaps.of(RecapWeek.startingOn(LocalDate.parse("2030-03-04")));

        assertThat(recap.fixedCharges().total()).isEqualByComparingTo("650.00");
        assertThat(recap.uncategorized().amount()).isEqualByComparingTo("12.50");
        assertThat(recap.uncategorized().count()).isEqualTo(1);
        assertThat(recap.total()).isEqualByComparingTo("662.50");
    }

    private void categorized(BankTransaction transaction, Category category) {
        assignments.save(TransactionCategory.manual(transaction, category, NOW));
    }

    private BankTransaction booked(String bookingDate, Direction direction, String amount) {
        return transactions.save(transaction(bookingDate, direction, amount).build());
    }

    private BankTransaction.BankTransactionBuilder transaction(String bookingDate, Direction direction,
                                                               String amount) {
        return BankTransaction.builder()
                .account(account)
                .status(TransactionStatus.BOOKED)
                .direction(direction)
                .amount(new BigDecimal(amount))
                .currency("EUR")
                .bookingDate(LocalDate.parse(bookingDate))
                .rawLabel("ACHAT CB FAKE SHOP")
                .label("ACHAT CB FAKE SHOP")
                .operationType("ACHAT CB")
                .entryReference("fake-ref-" + nextReference++);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClock {

        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}
