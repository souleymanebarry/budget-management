package com.barry.budgetmanagement.categorization;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * A rule not stored yet: proposed after a correction, or written by hand.
 *
 * @param name       shown in the rule list
 * @param priority   lowest value is evaluated first
 * @param categoryId category assigned when all conditions match
 * @param conditions all have to match
 */
public record RuleDraft(String name, int priority, UUID categoryId, List<Condition> conditions) {

    public RuleDraft {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(categoryId, "categoryId");
        conditions = List.copyOf(conditions);
    }

    /**
     * Builds the rule, not stored.
     *
     * @throws IllegalArgumentException if there is no condition, or one could not be evaluated
     */
    Rule toRule(Category category) {
        if (conditions.isEmpty()) {
            // A rule without condition matches nothing (see RuleMatcher): useless, so refused.
            throw new IllegalArgumentException("A rule needs at least one condition");
        }
        Rule rule = Rule.builder().name(name).priority(priority).category(category).build();
        conditions.forEach(condition -> rule.addCondition(condition.field(), condition.operator(), condition.value()));
        return rule;
    }

    /**
     * One condition of the rule, e.g. LABEL EQUALS "ACHAT CB FAKE SHOP".
     */
    public record Condition(RuleField field, RuleOperator operator, String value) {

        public Condition {
            Objects.requireNonNull(field, "field");
            Objects.requireNonNull(operator, "operator");
            Objects.requireNonNull(value, "value");
        }
    }
}
