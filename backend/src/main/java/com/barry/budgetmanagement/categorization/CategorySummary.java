package com.barry.budgetmanagement.categorization;

import java.util.UUID;

/**
 * A category as listed by the API.
 *
 * @param parentId parent category, {@code null} for a root one
 */
public record CategorySummary(UUID id, String name, CategoryKind kind, UUID parentId) {
}
