package com.barry.budgetmanagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.barry.budgetmanagement.account.Account;
import com.barry.budgetmanagement.account.AccountRepository;
import com.barry.budgetmanagement.account.Balance;
import com.barry.budgetmanagement.account.BalanceRepository;
import com.barry.budgetmanagement.account.BankConsent;
import com.barry.budgetmanagement.account.BankConsentRepository;
import com.barry.budgetmanagement.account.BankProvider;
import com.barry.budgetmanagement.budget.Budget;
import com.barry.budgetmanagement.budget.BudgetPeriod;
import com.barry.budgetmanagement.budget.BudgetRepository;
import com.barry.budgetmanagement.categorization.CategorizationOrigin;
import com.barry.budgetmanagement.categorization.Category;
import com.barry.budgetmanagement.categorization.CategoryKind;
import com.barry.budgetmanagement.categorization.CategoryRepository;
import com.barry.budgetmanagement.categorization.Rule;
import com.barry.budgetmanagement.categorization.RuleField;
import com.barry.budgetmanagement.categorization.RuleOperator;
import com.barry.budgetmanagement.categorization.RuleRepository;
import com.barry.budgetmanagement.categorization.TransactionCategory;
import com.barry.budgetmanagement.categorization.TransactionCategoryRepository;
import com.barry.budgetmanagement.sync.SyncRun;
import com.barry.budgetmanagement.sync.SyncRunRepository;
import com.barry.budgetmanagement.sync.SyncStatus;
import com.barry.budgetmanagement.sync.SyncTrigger;
import com.barry.budgetmanagement.transaction.BankTransaction;
import com.barry.budgetmanagement.transaction.BankTransactionRepository;
import com.barry.budgetmanagement.transaction.Direction;
import com.barry.budgetmanagement.transaction.TransactionStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

/**
 * Checks the Liquibase schema against the JPA mapping and the database constraints.
 * All data is invented.
 */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class DataModelIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-12-03");

    @Autowired private EntityManager entityManager;
    @Autowired private BankConsentRepository consents;
    @Autowired private AccountRepository accounts;
    @Autowired private BalanceRepository balances;
    @Autowired private SyncRunRepository syncRuns;
    @Autowired private BankTransactionRepository transactions;
    @Autowired private CategoryRepository categories;
    @Autowired private RuleRepository rules;
    @Autowired private TransactionCategoryRepository transactionCategories;
    @Autowired private BudgetRepository budgets;

    private Account account;
    private SyncRun syncRun;

    @BeforeEach
    void setUp() {
        BankConsent consent = consents.save(BankConsent.builder()
                .provider(BankProvider.ENABLE_BANKING)
                .bankName("Test Bank")
                .bankCountry("FR")
                .externalSessionId("session-test-1")
                .validUntil(NOW.plusSeconds(86_400))
                .build());
        account = account("account-key-test");
        account.attachConsent(consent, "account-uid-test-1");
        account = accounts.save(account);
        syncRun = syncRuns.save(SyncRun.builder()
                .account(account)
                .triggerType(SyncTrigger.SCHEDULED)
                .startedAt(NOW)
                .build());
    }

    @Test
    void persistsTheWholeModel() {
        BankTransaction transaction = transactions.save(booked("REF000000001")
                .rawPayload("{\"entry_reference\": \"REF000000001\", \"status\": \"BOOK\"}")
                .build());
        balances.save(Balance.builder()
                .account(account)
                .balanceType("XPCD")
                .amount(new BigDecimal("-12.34"))
                .currency("EUR")
                .observedAt(NOW)
                .syncRun(syncRun)
                .build());
        Category groceries = categories.save(category("Groceries", CategoryKind.STANDARD));
        Rule rule = rules.save(rule("Test market", 10, groceries)
                .addCondition(RuleField.OPERATION_TYPE, RuleOperator.EQUALS, "ACHAT CB")
                .addCondition(RuleField.LABEL, RuleOperator.CONTAINS, "test market"));
        transactionCategories.save(TransactionCategory.byRule(transaction, rule, NOW));
        budgets.save(Budget.builder()
                .category(groceries)
                .period(BudgetPeriod.MONTHLY)
                .amount(new BigDecimal("300.00"))
                .startDate(TODAY.withDayOfMonth(1))
                .build());
        syncRun.succeed(NOW.plusSeconds(5), 1, 1, 0);
        flushAndClear();

        BankTransaction reloaded = transactions.findById(transaction.getId()).orElseThrow();
        assertThat(reloaded.getId().version()).isEqualTo(7);
        assertThat(reloaded.getAmount()).isEqualByComparingTo("42.50");
        assertThat(reloaded.getRawPayload()).contains("\"entry_reference\"").contains("REF000000001");
        assertThat(entityManager.createNativeQuery(
                        "select jsonb_typeof(raw_payload) from bank_transaction where id = :id")
                .setParameter("id", transaction.getId())
                .getSingleResult())
                .isEqualTo("object");
        assertThat(transactionCategories.findById(transaction.getId()).orElseThrow().getOrigin())
                .isEqualTo(CategorizationOrigin.RULE);
        assertThat(rules.findByEnabledTrueOrderByPriorityAscCreatedAtAscIdAsc()).singleElement()
                .satisfies(r -> assertThat(r.getConditions()).hasSize(2));
        assertThat(balances.findFirstByAccountOrderByObservedAtDesc(account).orElseThrow().getAmount())
                .isEqualByComparingTo("-12.34");
        assertThat(syncRuns.findFirstByStatusOrderByStartedAtDesc(SyncStatus.SUCCESS)).isPresent();
    }

    @Test
    void rejectsTwoBookedTransactionsWithTheSameReference() {
        transactions.save(booked("REF000000002").build());
        flushAndClear();

        transactions.save(booked("REF000000002").build());
        assertThatThrownBy(this::flushAndClear)
                .isInstanceOf(ConstraintViolationException.class);
    }

    @Test
    void rejectsABookedTransactionWithoutReference() {
        assertThatThrownBy(() -> booked(null).build())
                .isInstanceOf(IllegalArgumentException.class);

        // The database refuses it too, whatever the way it is inserted.
        assertThatThrownBy(() -> entityManager.createNativeQuery("""
                        insert into bank_transaction (id, account_id, status, direction, amount, currency,
                            booking_date, raw_label, label, created_at)
                        values (gen_random_uuid(), :accountId, 'BOOKED', 'DEBIT', 1.00, 'EUR',
                            current_date, 'TEST', 'TEST', now())
                        """)
                .setParameter("accountId", account.getId())
                .executeUpdate())
                .isInstanceOf(ConstraintViolationException.class)
                .hasMessageContaining("ck_bank_transaction_booked_reference");
    }

    @Test
    void rejectsAConcurrentUpdateOfTheSameSyncRun() {
        flushAndClear();
        SyncRun loaded = syncRuns.findById(syncRun.getId()).orElseThrow();
        // Another process (e.g. the manual refresh) updates the same row in the meantime.
        entityManager.createNativeQuery("update sync_run set version = version + 1 where id = :id")
                .setParameter("id", syncRun.getId())
                .executeUpdate();

        loaded.succeed(NOW.plusSeconds(5), 0, 0, 0);

        assertThatThrownBy(() -> entityManager.flush())
                .isInstanceOf(OptimisticLockException.class);
    }

    @Test
    void acceptsIdenticalPendingTransactionsWithoutReference() {
        transactions.save(pending().build());
        transactions.save(pending().build());

        flushAndClear();

        assertThat(transactions.findByAccountAndStatusIn(account, List.of(TransactionStatus.PENDING))).hasSize(2);
    }

    @Test
    void deletingPendingTransactionsAlsoDeletesTheirCategory() {
        BankTransaction pending = transactions.save(pending().build());
        BankTransaction booked = transactions.save(booked("REF000000003").build());
        Category category = categories.save(category("Leisure", CategoryKind.STANDARD));
        transactionCategories.save(TransactionCategory.manual(pending, category, NOW));
        transactionCategories.save(TransactionCategory.manual(booked, category, NOW));
        flushAndClear();

        int deleted = transactions.deleteByAccountAndStatusIn(
                account, List.of(TransactionStatus.PENDING, TransactionStatus.SCHEDULED));

        assertThat(deleted).isEqualTo(1);
        assertThat(transactionCategories.findAll()).singleElement()
                .satisfies(c -> assertThat(c.getTransactionId()).isEqualTo(booked.getId()));
    }

    @Test
    void replayingRulesKeepsManualCorrections() {
        Category category = categories.save(category("Fake transport", CategoryKind.STANDARD));
        Rule rule = rules.save(rule("Test transport", 1, category)
                .addCondition(RuleField.LABEL, RuleOperator.CONTAINS, "test transport"));
        BankTransaction byRule = transactions.save(booked("REF000000004").build());
        BankTransaction byHand = transactions.save(booked("REF000000005").build());
        transactionCategories.save(TransactionCategory.byRule(byRule, rule, NOW));
        transactionCategories.save(TransactionCategory.manual(byHand, category, NOW));
        flushAndClear();

        transactionCategories.deleteAllAssignedByRules();

        assertThat(transactionCategories.findAll()).singleElement()
                .satisfies(c -> assertThat(c.getOrigin()).isEqualTo(CategorizationOrigin.MANUAL));
    }

    @Test
    void findsAnAccountByItsStableKeyAndRejectsDuplicates() {
        assertThat(accounts.findByProviderAndExternalAccountKey(BankProvider.ENABLE_BANKING, "account-key-test"))
                .isPresent();

        accounts.save(account("account-key-test"));
        assertThatThrownBy(this::flushAndClear)
                .isInstanceOf(ConstraintViolationException.class);
    }

    @Test
    void rejectsTwoRootCategoriesWithTheSameName() {
        categories.save(category("Housing", CategoryKind.FIXED_CHARGE));
        categories.save(category("Housing", CategoryKind.STANDARD));

        assertThatThrownBy(() -> categories.flush())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static Account account(String externalAccountKey) {
        return Account.builder()
                .provider(BankProvider.ENABLE_BANKING)
                .externalAccountKey(externalAccountKey)
                .currency("EUR")
                .build();
    }

    private static Category category(String name, CategoryKind kind) {
        return Category.builder().name(name).kind(kind).build();
    }

    private static Rule rule(String name, int priority, Category category) {
        return Rule.builder().name(name).priority(priority).category(category).build();
    }

    private BankTransaction.BankTransactionBuilder booked(String entryReference) {
        return BankTransaction.builder()
                .account(account)
                .status(TransactionStatus.BOOKED)
                .direction(Direction.DEBIT)
                .amount(new BigDecimal("42.50"))
                .currency("EUR")
                .bookingDate(TODAY)
                .rawLabel("ACHAT CB TEST MARKET\n01.12.26 CARTE NUMERO 000")
                .label("ACHAT CB TEST MARKET 01.12.26 CARTE NUMERO 000")
                .operationType("ACHAT CB")
                .entryReference(entryReference)
                .syncRun(syncRun);
    }

    private BankTransaction.BankTransactionBuilder pending() {
        return booked(null).status(TransactionStatus.PENDING);
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
