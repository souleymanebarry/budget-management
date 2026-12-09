package com.barry.budgetmanagement.categorization;

/**
 * A rule to create is refused: no condition, or a condition that could not be evaluated.
 */
public final class InvalidRuleException extends RuntimeException {

    InvalidRuleException(String message, Throwable cause) {
        super(message, cause);
    }
}
