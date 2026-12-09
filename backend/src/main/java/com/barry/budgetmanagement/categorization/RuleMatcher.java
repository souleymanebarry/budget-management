package com.barry.budgetmanagement.categorization;

import java.util.List;
import java.util.Optional;

/**
 * Evaluates the categorization rules on a transaction. Pure logic, no state.
 *
 * <p>A rule matches when all its conditions do. Label conditions compare whole words of the normalized
 * label: {@code CB} matches {@code ACHAT CB FAKE SHOP} but not {@code ACHAT CBX}.
 */
final class RuleMatcher {

    private RuleMatcher() {
    }

    /**
     * @param rules rules in evaluation order (see {@link RuleRepository})
     * @return the first rule that matches, if any
     */
    static Optional<Rule> firstMatch(List<Rule> rules, CategorizationInput input) {
        return rules.stream().filter(rule -> matches(rule, input)).findFirst();
    }

    static boolean matches(Rule rule, CategorizationInput input) {
        // A rule without condition would catch every transaction: treated as matching nothing.
        return !rule.getConditions().isEmpty()
                && rule.getConditions().stream().allMatch(condition -> matches(condition, input));
    }

    static boolean matches(RuleCondition condition, CategorizationInput input) {
        String value = condition.getValue();
        return switch (condition.getField()) {
            case LABEL -> matchesWords(input.label(), condition.getOperator(), LabelNormalizer.normalize(value));
            case OPERATION_TYPE -> input.operationType().equals(LabelNormalizer.normalize(value));
            case DIRECTION -> input.direction() == RuleField.direction(value);
            case AMOUNT -> {
                int comparison = input.amount().compareTo(RuleField.amount(value));
                yield condition.getOperator() == RuleOperator.GREATER_OR_EQUAL ? comparison >= 0 : comparison <= 0;
            }
        };
    }

    private static boolean matchesWords(String label, RuleOperator operator, String words) {
        return switch (operator) {
            case EQUALS -> label.equals(words);
            case STARTS_WITH -> (label + " ").startsWith(words + " ");
            case CONTAINS -> (" " + label + " ").contains(" " + words + " ");
            default -> throw new IllegalStateException("Operator not supported on LABEL: " + operator);
        };
    }
}
