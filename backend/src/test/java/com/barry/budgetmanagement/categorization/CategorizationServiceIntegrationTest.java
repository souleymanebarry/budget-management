package com.barry.budgetmanagement.categorization;

import static org.assertj.core.api.Assertions.assertThat;

import com.barry.budgetmanagement.TestcontainersConfiguration;
import com.barry.budgetmanagement.account.Account;
import com.barry.budgetmanagement.account.AccountRepository;
import com.barry.budgetmanagement.account.BankProvider;
import com.barry.budgetmanagement.sync.TransactionsSynchronized;
import com.barry.budgetmanagement.transaction.BankTransaction;
import com.barry.budgetmanagement.transaction.BankTransactionRepository;
import com.barry.budgetmanagement.transaction.Direction;
import com.barry.budgetmanagement.transaction.TransactionStatus;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Rules applied against PostgreSQL, with commits for real so that after-commit events are delivered.
 * All data is invented.
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({TestcontainersConfiguration.class, CategorizationService.class, CategorizeAfterSync.class,
        CategorizationServiceIntegrationTest.Config.class})
@ActiveProfiles("test")
class CategorizationServiceIntegrationTest {

    private static final Instant NOW = Instant.parse("2030-03-10T10:00:00Z");

    @Autowired
    CategorizationService service;
    @Autowired
    AccountRepository accounts;
    @Autowired
    BankTransactionRepository transactions;
    @Autowired
    CategoryRepository categories;
    @Autowired
    RuleRepository rules;
    @Autowired
    TransactionCategoryRepository assignments;
    @Autowired
    ApplicationEventPublisher publisher;
    @Autowired
    TransactionTemplate transactionTemplate;
    @Autowired
    DeliveredEvents events;

    private Account account;
    private Category groceries;
    private Category shopping;
    private int nextReference;

    @BeforeEach
    void setUp() {
        assignments.deleteAllInBatch();
        rules.deleteAllInBatch();
        transactions.deleteAllInBatch();
        accounts.deleteAllInBatch();
        // Only the categories of this test: the seeded ones belong to the migration.
        categories.deleteAllInBatch(categories.findAll().stream()
                .filter(category -> category.getName().startsWith("Fake ")).toList());
        events.clear();
        account = accounts.save(Account.builder().provider(BankProvider.ENABLE_BANKING)
                .externalAccountKey("fake-hash").currency("EUR").build());
        groceries = categories.save(Category.builder().name("Fake groceries").kind(CategoryKind.STANDARD).build());
        shopping = categories.save(Category.builder().name("Fake shopping").kind(CategoryKind.STANDARD).build());
    }

    @Test
    void categorizesWithTheFirstRuleByPriority() {
        BankTransaction market = booked("ACHAT CB FAKE MARKET 01.03.30 CARTE NUMERO 000", "12.00");
        BankTransaction shop = booked("ACHAT CB FAKE SHOP 02.03.30 CARTE NUMERO 000", "30.00");
        BankTransaction unknown = booked("VIREMENT DE FAKE SENDER", "50.00");
        rule("Fake card purchases", 20, shopping, RuleField.OPERATION_TYPE, RuleOperator.EQUALS, "ACHAT CB");
        rule("Fake market", 10, groceries, RuleField.LABEL, RuleOperator.CONTAINS, "fake market");

        assertThat(service.categorizeUncategorized(account.getId())).isEqualTo(2);

        assertThat(categoryNames()).containsOnly(
                Map.entry(market.getId(), "Fake groceries"),
                Map.entry(shop.getId(), "Fake shopping"));
        assertThat(categoryNames()).doesNotContainKey(unknown.getId());
    }

    @Test
    void samePriorityOldestRuleFirst() {
        BankTransaction shop = booked("ACHAT CB FAKE SHOP", "30.00");
        rule("Fake older", 10, shopping, RuleField.LABEL, RuleOperator.CONTAINS, "FAKE SHOP");
        rule("Fake newer", 10, groceries, RuleField.LABEL, RuleOperator.CONTAINS, "FAKE SHOP");

        service.categorizeUncategorized(account.getId());

        assertThat(categoryNames()).containsEntry(shop.getId(), "Fake shopping");
    }

    @Test
    void disabledRuleIsIgnored() {
        booked("ACHAT CB FAKE SHOP", "30.00");
        Rule rule = rule("Fake shop", 10, shopping, RuleField.LABEL, RuleOperator.CONTAINS, "FAKE SHOP");
        rule.disable();
        rules.save(rule);

        assertThat(service.categorizeUncategorized(account.getId())).isZero();
    }

    @Test
    void replayRecomputesRuleAssignmentsAndKeepsManualOnes() {
        BankTransaction byRule = booked("ACHAT CB FAKE SHOP", "30.00");
        BankTransaction byHand = booked("ACHAT CB FAKE SHOP", "45.00");
        Rule shop = rule("Fake shop", 10, shopping, RuleField.LABEL, RuleOperator.CONTAINS, "FAKE SHOP");
        assignments.save(TransactionCategory.manual(byHand, groceries, NOW));
        service.categorizeUncategorized(account.getId());
        // The rules change: only what rules assigned moves.
        shop.disable();
        rules.save(shop);
        rule("Fake shop as groceries", 10, groceries, RuleField.LABEL, RuleOperator.CONTAINS, "FAKE SHOP");
        rule("Fake big shop", 5, shopping, RuleField.AMOUNT, RuleOperator.GREATER_OR_EQUAL, "40");

        assertThat(service.replay()).isEqualTo(1);

        assertThat(categoryNames()).containsOnly(
                Map.entry(byRule.getId(), "Fake groceries"),
                Map.entry(byHand.getId(), "Fake groceries"));
        assertThat(assignments.findById(byHand.getId())).get()
                .extracting(TransactionCategory::getOrigin).isEqualTo(CategorizationOrigin.MANUAL);
    }

    @Test
    void deletingARuleCategorizesItsTransactionsAgainWithTheOtherRules() {
        BankTransaction shop = booked("ACHAT CB FAKE SHOP", "30.00");
        Rule precise = rule("Fake shop", 10, groceries, RuleField.LABEL, RuleOperator.CONTAINS, "FAKE SHOP");
        rule("Fake card purchases", 20, shopping, RuleField.OPERATION_TYPE, RuleOperator.EQUALS, "ACHAT CB");
        service.categorizeUncategorized(account.getId());

        service.deleteRule(precise.getId());

        assertThat(rules.findById(precise.getId())).isEmpty();
        assertThat(categoryNames()).containsOnly(Map.entry(shop.getId(), "Fake shopping"));
    }

    @Test
    void announcesCategorizedTransactionsAfterCommit() {
        BankTransaction shop = booked("ACHAT CB FAKE SHOP", "30.00");
        booked("VIREMENT DE FAKE SENDER", "50.00");
        rule("Fake shop", 10, shopping, RuleField.LABEL, RuleOperator.CONTAINS, "FAKE SHOP");

        service.categorizeUncategorized(account.getId());
        service.categorizeUncategorized(account.getId());

        assertThat(events.received).containsExactly(new TransactionsCategorized(account.getId(), List.of(shop.getId())));
    }

    @Test
    void categorizesOnceTheSyncIsCommitted() {
        BankTransaction shop = booked("ACHAT CB FAKE SHOP", "30.00");
        rule("Fake shop", 10, shopping, RuleField.LABEL, RuleOperator.CONTAINS, "FAKE SHOP");

        transactionTemplate.executeWithoutResult(status ->
                publisher.publishEvent(new TransactionsSynchronized(account.getId(), UUID.randomUUID())));

        assertThat(categoryNames()).containsOnly(Map.entry(shop.getId(), "Fake shopping"));
        assertThat(events.received).singleElement()
                .extracting(TransactionsCategorized::transactionIds).isEqualTo(List.of(shop.getId()));
    }

    @Test
    void rolledBackSyncCategorizesNothing() {
        booked("ACHAT CB FAKE SHOP", "30.00");
        rule("Fake shop", 10, shopping, RuleField.LABEL, RuleOperator.CONTAINS, "FAKE SHOP");

        transactionTemplate.executeWithoutResult(status -> {
            publisher.publishEvent(new TransactionsSynchronized(account.getId(), UUID.randomUUID()));
            status.setRollbackOnly();
        });

        assertThat(assignments.count()).isZero();
    }

    private Rule rule(String name, int priority, Category category, RuleField field, RuleOperator operator,
                      String value) {
        return rules.save(Rule.builder().name(name).priority(priority).category(category).build()
                .addCondition(field, operator, value));
    }

    private BankTransaction booked(String label, String amount) {
        return transactions.save(BankTransaction.builder()
                .account(account)
                .status(TransactionStatus.BOOKED)
                .direction(Direction.DEBIT)
                .amount(new BigDecimal(amount))
                .currency("EUR")
                .bookingDate(LocalDate.parse("2030-03-01"))
                .rawLabel(label)
                .label(label)
                .operationType(label.startsWith("ACHAT CB") ? "ACHAT CB" : null)
                .entryReference("fake-ref-" + nextReference++)
                .build());
    }

    private Map<UUID, String> categoryNames() {
        return transactionTemplate.execute(status -> assignments.findAll().stream()
                .collect(Collectors.toMap(TransactionCategory::getTransactionId,
                        assignment -> assignment.getCategory().getName())));
    }

    /**
     * Consumer of the categorization event, listening like the real ones: after commit.
     */
    static class DeliveredEvents {
        final List<TransactionsCategorized> received = new ArrayList<>();

        void clear() {
            received.clear();
        }

        @TransactionalEventListener
        void on(TransactionsCategorized event) {
            received.add(event);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Config {
        @Bean
        DeliveredEvents deliveredEvents() {
            return new DeliveredEvents();
        }

        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}
