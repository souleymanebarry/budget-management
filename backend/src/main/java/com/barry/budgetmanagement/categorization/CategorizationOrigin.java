package com.barry.budgetmanagement.categorization;

public enum CategorizationOrigin {
    /**
     * Set by a rule: replaced when rules are replayed.
     */
    RULE,
    /**
     * Set by hand: kept when rules are replayed.
     */
    MANUAL
}
