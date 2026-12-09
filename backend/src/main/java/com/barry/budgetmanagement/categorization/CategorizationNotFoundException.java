package com.barry.budgetmanagement.categorization;

import java.util.UUID;

/**
 * A transaction, category or rule named in a request does not exist.
 */
public final class CategorizationNotFoundException extends RuntimeException {

    CategorizationNotFoundException(String what, UUID id) {
        super(what + " not found: " + id);
    }
}
