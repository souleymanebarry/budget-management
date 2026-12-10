package com.barry.budgetmanagement.categorization;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Manual correction of the category of a transaction. The category is a sub-resource replaced as a whole
 * ({@code PUT}): the transaction itself, raw bank data, never changes.
 */
@RestController
@RequestMapping("/api/transactions/{transactionId}/category")
class TransactionCategoryController {

    private final CorrectionService corrections;

    TransactionCategoryController(CorrectionService corrections) {
        this.corrections = corrections;
    }

    /**
     * Corrects the category of a booked transaction.
     *
     * @return 200 with the rule proposed from the correction ({@code null} when none), 404 if the transaction or
     * the category does not exist, 409 if the transaction is pending or scheduled
     */
    @PutMapping
    CorrectionResponse correct(@PathVariable UUID transactionId, @Valid @RequestBody CorrectionRequest request) {
        return new CorrectionResponse(corrections.correct(transactionId, request.categoryId()).orElse(null));
    }

    /**
     * Removes the manual correction: rules categorize the transaction again.
     *
     * @return 204, also when there was no correction; 404 if the transaction does not exist
     */
    @DeleteMapping
    ResponseEntity<Void> uncorrect(@PathVariable UUID transactionId) {
        corrections.uncorrect(transactionId);
        return ResponseEntity.noContent().build();
    }

    record CorrectionRequest(@NotNull UUID categoryId) {
    }

    /**
     * @param proposedRule rule to propose to the user, {@code null} when the label has no word to build it on
     */
    record CorrectionResponse(RuleProposal proposedRule) {
    }
}
