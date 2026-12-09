package com.barry.budgetmanagement.categorization;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNoException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RuleConditionValidationTest {

    @ParameterizedTest(name = "{0} {1} \"{2}\"")
    @CsvSource({
            "LABEL,          CONTAINS,         fake shop",
            "LABEL,          STARTS_WITH,      ACHAT CB",
            "OPERATION_TYPE, EQUALS,           ACHAT CB",
            "DIRECTION,      EQUALS,           credit",
            "AMOUNT,         GREATER_OR_EQUAL, 0",
            "AMOUNT,         LESS_OR_EQUAL,    19.99"
    })
    void acceptsValidCondition(RuleField field, RuleOperator operator, String value) {
        assertThatNoException().isThrownBy(() -> rule().addCondition(field, operator, value));
    }

    @ParameterizedTest(name = "{0} {1} \"{2}\"")
    @CsvSource({
            "AMOUNT,         CONTAINS,         12",
            "LABEL,          GREATER_OR_EQUAL, FAKE",
            "DIRECTION,      CONTAINS,         DEBIT",
            "OPERATION_TYPE, STARTS_WITH,      ACHAT",
            "AMOUNT,         LESS_OR_EQUAL,    twelve",
            "AMOUNT,         LESS_OR_EQUAL,    -5",
            "DIRECTION,      EQUALS,           OUT",
            "LABEL,          CONTAINS,         '12/01 *'",
            "LABEL,          CONTAINS,         ''"
    })
    void refusesConditionThatCouldNotBeEvaluated(RuleField field, RuleOperator operator, String value) {
        assertThatIllegalArgumentException().isThrownBy(() -> rule().addCondition(field, operator, value));
    }

    private static Rule rule() {
        return Rule.builder().name("Fake rule").priority(1)
                .category(Category.builder().name("Fake category").kind(CategoryKind.STANDARD).build()).build();
    }
}
