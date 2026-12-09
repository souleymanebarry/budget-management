package com.barry.budgetmanagement.categorization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.barry.budgetmanagement.TestcontainersConfiguration;
import com.barry.budgetmanagement.account.Account;
import com.barry.budgetmanagement.account.AccountRepository;
import com.barry.budgetmanagement.account.BankProvider;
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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Manual corrections, rule proposals and rule creation against PostgreSQL, with real commits.
 * All data is invented.
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({TestcontainersConfiguration.class, CategorizationService.class, CorrectionService.class,
        CorrectionServiceIntegrationTest.Config.class})
@ActiveProfiles("test")
class CorrectionServiceIntegrationTest {

    private static final Instant NOW = Instant.parse("2030-03-10T10:00:00Z");
    private static final String SHOP_LABEL = "ACHAT CB FAKE SHOP 01.03.30 CARTE NUMERO 000";

    @Autowired
    CorrectionService corrections;
    @Autowired
    CategorizationService categorization;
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
    void correctionReplacesRuleAssignmentAndSurvivesReplay() {
        BankTransaction shop = booked(SHOP_LABEL);
        rule("Fake card purchases", 20, shopping, RuleField.OPERATION_TYPE, "ACHAT CB");
        categorization.categorizeUncategorized(account.getId());
        events.clear();

        corrections.correct(shop.getId(), groceries.getId());
        categorization.replay();

        assertThat(assignment(shop)).isEqualTo(Map.entry("Fake groceries", CategorizationOrigin.MANUAL));
        assertThat(events.received).first()
                .isEqualTo(new TransactionsCategorized(account.getId(), List.of(shop.getId())));
    }

    @Test
    void correctionOfUncategorizedTransaction() {
        BankTransaction shop = booked(SHOP_LABEL);

        corrections.correct(shop.getId(), groceries.getId());

        assertThat(assignment(shop)).isEqualTo(Map.entry("Fake groceries", CategorizationOrigin.MANUAL));
    }

    @Test
    void pendingTransactionCannotBeCorrected() {
        BankTransaction pending = transactions.save(transaction(SHOP_LABEL, Direction.DEBIT)
                .status(TransactionStatus.PENDING).entryReference(null).build());

        assertThatThrownBy(() -> corrections.correct(pending.getId(), groceries.getId()))
                .isInstanceOf(TransactionNotCorrectableException.class);
        assertThat(assignments.count()).isZero();
    }

    @Test
    void unknownTransactionOrCategoryIsReported() {
        BankTransaction shop = booked(SHOP_LABEL);

        assertThatThrownBy(() -> corrections.correct(UUID.randomUUID(), groceries.getId()))
                .isInstanceOf(CategorizationNotFoundException.class);
        assertThatThrownBy(() -> corrections.correct(shop.getId(), UUID.randomUUID()))
                .isInstanceOf(CategorizationNotFoundException.class);
        assertThatThrownBy(() -> corrections.uncorrect(UUID.randomUUID()))
                .isInstanceOf(CategorizationNotFoundException.class);
    }

    @Test
    void uncorrectLetsRulesCategorizeAgain() {
        BankTransaction shop = booked(SHOP_LABEL);
        rule("Fake card purchases", 20, shopping, RuleField.OPERATION_TYPE, "ACHAT CB");
        corrections.correct(shop.getId(), groceries.getId());

        corrections.uncorrect(shop.getId());

        assertThat(assignment(shop)).isEqualTo(Map.entry("Fake shopping", CategorizationOrigin.RULE));
    }

    @Test
    void uncorrectKeepsRuleAssignment() {
        BankTransaction shop = booked(SHOP_LABEL);
        Rule cardPurchases = rule("Fake card purchases", 20, shopping, RuleField.OPERATION_TYPE, "ACHAT CB");
        categorization.categorizeUncategorized(account.getId());

        corrections.uncorrect(shop.getId());

        assertThat(assignment(shop)).isEqualTo(Map.entry("Fake shopping", CategorizationOrigin.RULE));
        UUID assignedBy = transactionTemplate.execute(status -> assignments.findById(shop.getId()).orElseThrow()
                .getRule().getId());
        assertThat(assignedBy).isEqualTo(cardPurchases.getId());
    }

    @Test
    void proposesRuleOnWholeNormalizedLabelBeforeEveryRule() {
        BankTransaction corrected = booked(SHOP_LABEL);
        booked("ACHAT CB FAKE SHOP 15.03.30 CARTE NUMERO 000");
        BankTransaction categorizedElsewhere = booked("ACHAT CB Fake.Shop 20.03.30 CARTE NUMERO 000");
        booked("ACHAT CB FAKE MARKET 02.03.30 CARTE NUMERO 000");
        transactions.save(transaction(SHOP_LABEL, Direction.CREDIT).entryReference("fake-refund").build());
        assignments.save(TransactionCategory.manual(categorizedElsewhere, shopping, NOW));
        rule("Fake card purchases", 20, shopping, RuleField.OPERATION_TYPE, "ACHAT CB");

        RuleProposal proposal = corrections.correct(corrected.getId(), groceries.getId()).orElseThrow();

        assertThat(proposal.rule()).isEqualTo(new RuleDraft("ACHAT CB FAKE SHOP CARTE NUMERO", 10, groceries.getId(),
                List.of(new RuleDraft.Condition(RuleField.LABEL, RuleOperator.EQUALS, "ACHAT CB FAKE SHOP CARTE NUMERO"),
                        new RuleDraft.Condition(RuleField.DIRECTION, RuleOperator.EQUALS, "DEBIT"))));
        // The three debits at the shop; the refund (credit) and the market do not match.
        assertThat(proposal.matching()).isEqualTo(3);
        // The uncategorized one and the one in another category; the corrected one already has it.
        assertThat(proposal.changing()).isEqualTo(2);
    }

    @Test
    void firstRuleEverGetsDefaultPriority() {
        BankTransaction shop = booked(SHOP_LABEL);

        assertThat(corrections.correct(shop.getId(), groceries.getId()).orElseThrow().rule().priority())
                .isEqualTo(CorrectionService.PRIORITY_STEP);
    }

    @Test
    void noProposalWhenLabelHasNoWord() {
        BankTransaction digitsOnly = booked("01/03/30 0000 1234,56");

        assertThat(corrections.correct(digitsOnly.getId(), groceries.getId())).isEmpty();
    }

    @Test
    void createdRuleAppliesToHistoryAndKeepsCorrections() {
        BankTransaction corrected = booked(SHOP_LABEL);
        BankTransaction other = booked("ACHAT CB FAKE SHOP 15.03.30 CARTE NUMERO 000");
        RuleProposal proposal = corrections.correct(corrected.getId(), groceries.getId()).orElseThrow();
        RuleDraft toShopping = new RuleDraft("Fake shop", proposal.rule().priority(), shopping.getId(),
                proposal.rule().conditions());

        Rule rule = categorization.createRule(toShopping);

        assertThat(rules.findById(rule.getId())).isPresent();
        assertThat(assignment(other)).isEqualTo(Map.entry("Fake shopping", CategorizationOrigin.RULE));
        assertThat(assignment(corrected)).isEqualTo(Map.entry("Fake groceries", CategorizationOrigin.MANUAL));
    }

    @Test
    void invalidRuleIsRefused() {
        assertThatThrownBy(() -> categorization.createRule(new RuleDraft("Fake empty", 10, shopping.getId(), List.of())))
                .isInstanceOf(InvalidRuleException.class);
        assertThatThrownBy(() -> categorization.createRule(new RuleDraft("Fake invalid", 10, shopping.getId(),
                List.of(new RuleDraft.Condition(RuleField.AMOUNT, RuleOperator.CONTAINS, "12")))))
                .isInstanceOf(InvalidRuleException.class);
        assertThatThrownBy(() -> categorization.createRule(new RuleDraft("Fake unknown", 10, UUID.randomUUID(),
                List.of(new RuleDraft.Condition(RuleField.DIRECTION, RuleOperator.EQUALS, "DEBIT")))))
                .isInstanceOf(CategorizationNotFoundException.class);
        assertThat(rules.count()).isZero();
    }

    private Rule rule(String name, int priority, Category category, RuleField field, String value) {
        return rules.save(Rule.builder().name(name).priority(priority).category(category).build()
                .addCondition(field, RuleOperator.EQUALS, value));
    }

    private BankTransaction booked(String label) {
        return transactions.save(transaction(label, Direction.DEBIT).build());
    }

    private BankTransaction.BankTransactionBuilder transaction(String label, Direction direction) {
        return BankTransaction.builder()
                .account(account)
                .status(TransactionStatus.BOOKED)
                .direction(direction)
                .amount(new BigDecimal("30.00"))
                .currency("EUR")
                .bookingDate(LocalDate.parse("2030-03-01"))
                .rawLabel(label)
                .label(label)
                .operationType(label.startsWith("ACHAT CB") ? "ACHAT CB" : null)
                .entryReference("fake-ref-" + nextReference++);
    }

    private Map.Entry<String, CategorizationOrigin> assignment(BankTransaction transaction) {
        return transactionTemplate.execute(status -> assignments.findById(transaction.getId())
                .map(assignment -> Map.entry(assignment.getCategory().getName(), assignment.getOrigin()))
                .orElse(null));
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
