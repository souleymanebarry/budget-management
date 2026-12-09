package com.barry.budgetmanagement.categorization;

import static org.assertj.core.api.Assertions.assertThat;

import com.barry.budgetmanagement.transaction.Direction;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * All labels are invented.
 */
class RuleMatcherTest {

    private static final Category SHOPPING = Category.builder().name("Fake shopping").kind(CategoryKind.STANDARD).build();
    private static final CategorizationInput FAKE_SHOP = input("ACHAT CB FAKE SHOP CARTE NUMERO", "ACHAT CB",
            "42.50");

    @ParameterizedTest(name = "LABEL {0} \"{1}\" -> {2}")
    @CsvSource({
            "CONTAINS,    fake shop,          true",
            "CONTAINS,    Fake.Shop 01/12,    true",
            "CONTAINS,    SHOP CARTE,         true",
            "CONTAINS,    SHO,                false",
            "CONTAINS,    CB FAKE SHOPPING,   false",
            "STARTS_WITH, achat cb,           true",
            "STARTS_WITH, ACHAT C,            false",
            "STARTS_WITH, FAKE SHOP,          false",
            "EQUALS,      achat cb fake shop carte numero, true",
            "EQUALS,      ACHAT CB FAKE SHOP, false"
    })
    void labelComparesWholeWordsOfTheNormalizedLabel(RuleOperator operator, String value, boolean expected) {
        assertThat(RuleMatcher.matches(rule(RuleField.LABEL, operator, value), FAKE_SHOP)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0} {1} \"{2}\" -> {3}")
    @CsvSource({
            "OPERATION_TYPE, EQUALS,           achat cb,  true",
            "OPERATION_TYPE, EQUALS,           ACHAT,     false",
            "DIRECTION,      EQUALS,           debit,     true",
            "DIRECTION,      EQUALS,           CREDIT,    false",
            "AMOUNT,         GREATER_OR_EQUAL, 42.50,     true",
            "AMOUNT,         GREATER_OR_EQUAL, 42.51,     false",
            "AMOUNT,         LESS_OR_EQUAL,    42.5,      true",
            "AMOUNT,         LESS_OR_EQUAL,    42.49,     false"
    })
    void otherFields(RuleField field, RuleOperator operator, String value, boolean expected) {
        assertThat(RuleMatcher.matches(rule(field, operator, value), FAKE_SHOP)).isEqualTo(expected);
    }

    @Test
    void operationTypeNeverMatchesTransactionWithoutOne() {
        CategorizationInput withoutType = input("FAKE SHOP", "", "10");

        assertThat(RuleMatcher.matches(rule(RuleField.OPERATION_TYPE, RuleOperator.EQUALS, "ACHAT CB"), withoutType))
                .isFalse();
    }

    @Test
    void allConditionsMustMatch() {
        Rule smallShopPurchase = rule(RuleField.LABEL, RuleOperator.CONTAINS, "FAKE SHOP")
                .addCondition(RuleField.DIRECTION, RuleOperator.EQUALS, "DEBIT")
                .addCondition(RuleField.AMOUNT, RuleOperator.LESS_OR_EQUAL, "20");

        assertThat(RuleMatcher.matches(smallShopPurchase, FAKE_SHOP)).isFalse();
        assertThat(RuleMatcher.matches(smallShopPurchase, input("ACHAT CB FAKE SHOP", "ACHAT CB", "19.99")))
                .isTrue();
    }

    @Test
    void ruleWithoutConditionMatchesNothing() {
        Rule empty = Rule.builder().name("Fake empty").priority(1).category(SHOPPING).build();

        assertThat(RuleMatcher.matches(empty, FAKE_SHOP)).isFalse();
    }

    @Test
    void firstMatchingRuleInOrderWins() {
        Rule noMatch = rule(RuleField.LABEL, RuleOperator.CONTAINS, "OTHER SHOP");
        Rule broad = rule(RuleField.OPERATION_TYPE, RuleOperator.EQUALS, "ACHAT CB");
        Rule precise = rule(RuleField.LABEL, RuleOperator.CONTAINS, "FAKE SHOP");

        assertThat(RuleMatcher.firstMatch(List.of(noMatch, broad, precise), FAKE_SHOP)).containsSame(broad);
        assertThat(RuleMatcher.firstMatch(List.of(noMatch), FAKE_SHOP)).isEmpty();
    }

    private static Rule rule(RuleField field, RuleOperator operator, String value) {
        return Rule.builder().name("Fake rule").priority(1).category(SHOPPING).build()
                .addCondition(field, operator, value);
    }

    private static CategorizationInput input(String label, String operationType, String amount) {
        return new CategorizationInput(label, operationType, Direction.DEBIT, new BigDecimal(amount));
    }
}
