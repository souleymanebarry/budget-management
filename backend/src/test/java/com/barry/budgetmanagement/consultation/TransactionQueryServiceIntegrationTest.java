package com.barry.budgetmanagement.consultation;

import static org.assertj.core.api.Assertions.assertThat;

import com.barry.budgetmanagement.TestcontainersConfiguration;
import com.barry.budgetmanagement.account.Account;
import com.barry.budgetmanagement.account.AccountRepository;
import com.barry.budgetmanagement.account.BankProvider;
import com.barry.budgetmanagement.categorization.CategorizationOrigin;
import com.barry.budgetmanagement.categorization.Category;
import com.barry.budgetmanagement.categorization.CategoryKind;
import com.barry.budgetmanagement.categorization.CategoryRepository;
import com.barry.budgetmanagement.categorization.TransactionCategory;
import com.barry.budgetmanagement.categorization.TransactionCategoryRepository;
import com.barry.budgetmanagement.transaction.BankTransaction;
import com.barry.budgetmanagement.transaction.BankTransactionRepository;
import com.barry.budgetmanagement.transaction.Direction;
import com.barry.budgetmanagement.transaction.TransactionStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.test.context.ActiveProfiles;

/**
 * Filters and paging of the transaction list against PostgreSQL. All data is invented.
 */
@DataJpaTest
@Import({TestcontainersConfiguration.class, TransactionQueryService.class})
@ActiveProfiles("test")
class TransactionQueryServiceIntegrationTest {

    private static final Instant NOW = Instant.parse("2030-03-10T10:00:00Z");

    @Autowired
    TransactionQueryService queries;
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
    private BankTransaction marchFirst;
    private BankTransaction marchTenth;
    private BankTransaction marchTwentieth;
    private BankTransaction pending;
    private int nextReference;

    @BeforeEach
    void setUp() {
        account = accounts.save(Account.builder().provider(BankProvider.ENABLE_BANKING)
                .externalAccountKey("fake-hash").currency("EUR").build());
        groceries = categories.save(Category.builder().name("Fake groceries").kind(CategoryKind.STANDARD).build());
        Category shopping = categories.save(Category.builder().name("Fake shopping").kind(CategoryKind.STANDARD).build());
        marchFirst = booked("2030-03-01");
        marchTenth = booked("2030-03-10");
        marchTwentieth = booked("2030-03-20");
        pending = transactions.save(transaction("2030-03-21").status(TransactionStatus.PENDING).entryReference(null)
                .build());
        assignments.save(TransactionCategory.manual(marchFirst, groceries, NOW));
        assignments.save(TransactionCategory.manual(marchTenth, shopping, NOW));
    }

    @Test
    void withoutFilterListsAllMostRecentFirstWithTheirCategory() {
        Page<TransactionView> page = queries.find(noFilter(), 0, 50);

        assertThat(page.getContent()).extracting(TransactionView::id)
                .containsExactly(pending.getId(), marchTwentieth.getId(), marchTenth.getId(), marchFirst.getId());
        assertThat(page.getContent().getLast().category()).isEqualTo(new TransactionView.CategoryView(
                groceries.getId(), "Fake groceries", CategoryKind.STANDARD, CategorizationOrigin.MANUAL));
        assertThat(page.getContent().getFirst().category()).isNull();
    }

    @Test
    void filtersByPeriodIncludingBothEnds() {
        assertThat(ids(new TransactionFilter(LocalDate.parse("2030-03-10"), LocalDate.parse("2030-03-20"), null, null,
                null))).containsExactly(marchTwentieth.getId(), marchTenth.getId());
    }

    @Test
    void filtersByCategory() {
        assertThat(ids(new TransactionFilter(null, null, groceries.getId(), null, null)))
                .containsExactly(marchFirst.getId());
    }

    @Test
    void filtersUncategorized() {
        assertThat(ids(new TransactionFilter(null, null, null, true, null)))
                .containsExactly(pending.getId(), marchTwentieth.getId());
    }

    @Test
    void filtersByStatus() {
        assertThat(ids(new TransactionFilter(null, null, null, null, TransactionStatus.PENDING)))
                .containsExactly(pending.getId());
    }

    @Test
    void combinesFilters() {
        assertThat(ids(new TransactionFilter(LocalDate.parse("2030-03-05"), null, null, true, TransactionStatus.BOOKED)))
                .containsExactly(marchTwentieth.getId());
    }

    @Test
    void pagesKeepTheOrder() {
        Page<TransactionView> second = queries.find(noFilter(), 1, 3);

        assertThat(second.getTotalElements()).isEqualTo(4);
        assertThat(second.getTotalPages()).isEqualTo(2);
        assertThat(second.getContent()).extracting(TransactionView::id).containsExactly(marchFirst.getId());
    }

    private List<UUID> ids(TransactionFilter filter) {
        return queries.find(filter, 0, 50).map(TransactionView::id).getContent();
    }

    private static TransactionFilter noFilter() {
        return new TransactionFilter(null, null, null, null, null);
    }

    private BankTransaction booked(String bookingDate) {
        return transactions.save(transaction(bookingDate).build());
    }

    private BankTransaction.BankTransactionBuilder transaction(String bookingDate) {
        return BankTransaction.builder()
                .account(account)
                .status(TransactionStatus.BOOKED)
                .direction(Direction.DEBIT)
                .amount(new BigDecimal("12.30"))
                .currency("EUR")
                .bookingDate(LocalDate.parse(bookingDate))
                .rawLabel("ACHAT CB FAKE SHOP")
                .label("ACHAT CB FAKE SHOP")
                .operationType("ACHAT CB")
                .entryReference("fake-ref-" + nextReference++);
    }
}
