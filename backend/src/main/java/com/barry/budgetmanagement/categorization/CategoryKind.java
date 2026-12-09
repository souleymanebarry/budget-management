package com.barry.budgetmanagement.categorization;

public enum CategoryKind {
    STANDARD,
    /**
     * Transfers between own accounts: excluded from every spending calculation.
     */
    INTERNAL_TRANSFER,
    /**
     * Rent, insurance, taxes...: kept apart from variable spending and from subscriptions.
     */
    FIXED_CHARGE,
    /**
     * Streaming, software, memberships...: recurring like fixed charges, but optional and managed apart.
     */
    SUBSCRIPTION,
    /**
     * Salary and other earnings: excluded from spending. Refunds stay in the category of the original purchase.
     */
    INCOME;

    /**
     * Whether transactions of this kind count in spending: budgets, recaps and alerts. The single place where
     * internal transfers and income are excluded.
     */
    public boolean countsAsSpending() {
        return this != INTERNAL_TRANSFER && this != INCOME;
    }
}
