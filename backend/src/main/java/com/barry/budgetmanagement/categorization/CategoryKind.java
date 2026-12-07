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
    FIXED_CHARGE
}
