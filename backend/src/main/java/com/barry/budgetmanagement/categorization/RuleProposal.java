package com.barry.budgetmanagement.categorization;

/**
 * Rule proposed after a manual correction, not stored: to accept as is, change or ignore.
 *
 * @param rule     the rule to create
 * @param matching transactions it would apply to, the corrected one included
 * @param changing among them, those whose category would change (uncategorized ones included)
 */
public record RuleProposal(RuleDraft rule, int matching, int changing) {
}
