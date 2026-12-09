package com.barry.budgetmanagement.categorization;

import com.barry.budgetmanagement.transaction.BankTransaction;
import com.barry.budgetmanagement.transaction.BankTransactionRepository;
import com.barry.budgetmanagement.transaction.TransactionStatus;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manual corrections of the category of a transaction, and the rule proposed from each of them so that the
 * same case is not corrected again every month.
 */
@Service
@RequiredArgsConstructor
public class CorrectionService {

    /**
     * Priority of the first rule ever, and gap left before the rule evaluated first.
     */
    static final int PRIORITY_STEP = 10;
    private static final int MAX_NAME_LENGTH = 100;

    private final BankTransactionRepository transactions;
    private final CategoryRepository categories;
    private final RuleRepository rules;
    private final TransactionCategoryRepository assignments;
    private final CategorizationService categorization;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    /**
     * Sets the category of a booked transaction by hand, replacing what a rule or an earlier correction set.
     *
     * @return the rule proposed from the correction, empty when the label has no word to build it on
     * @throws CategorizationNotFoundException     if the transaction or the category does not exist
     * @throws TransactionNotCorrectableException if the transaction is pending or scheduled
     */
    @Transactional
    public Optional<RuleProposal> correct(UUID transactionId, UUID categoryId) {
        BankTransaction transaction = transactions.findById(transactionId)
                .orElseThrow(() -> new CategorizationNotFoundException("Transaction", transactionId));
        if (transaction.getStatus() != TransactionStatus.BOOKED) {
            throw new TransactionNotCorrectableException(
                    "Transaction " + transaction.getStatus() + ": it can be corrected once booked");
        }
        Category category = categories.findById(categoryId)
                .orElseThrow(() -> new CategorizationNotFoundException("Category", categoryId));
        assignments.findById(transactionId).ifPresentOrElse(
                assignment -> assignment.correct(category, clock.instant()),
                () -> assignments.save(TransactionCategory.manual(transaction, category, clock.instant())));
        assignments.flush();
        events.publishEvent(new TransactionsCategorized(transaction.getAccount().getId(), List.of(transactionId)));
        return propose(transaction, category);
    }

    /**
     * Removes the manual correction of a transaction: rules categorize it again. Does nothing when its
     * category was not set by hand.
     *
     * @throws CategorizationNotFoundException if the transaction does not exist
     */
    @Transactional
    public void uncorrect(UUID transactionId) {
        BankTransaction transaction = transactions.findById(transactionId)
                .orElseThrow(() -> new CategorizationNotFoundException("Transaction", transactionId));
        Optional<TransactionCategory> correction = assignments.findById(transactionId)
                .filter(assignment -> assignment.getOrigin() == CategorizationOrigin.MANUAL);
        if (correction.isPresent()) {
            assignments.delete(correction.get());
            assignments.flush();
            categorization.categorizeUncategorized(transaction.getAccount().getId());
        }
    }

    /**
     * Proposes a rule matching the whole normalized label and the direction: precise, it can be widened by
     * hand. Placed before every existing rule, a correction being an explicit choice.
     */
    private Optional<RuleProposal> propose(BankTransaction corrected, Category category) {
        String label = LabelNormalizer.normalize(corrected.getLabel());
        if (label.isEmpty()) {
            return Optional.empty();
        }
        int priority = rules.findLowestPriority().map(lowest -> lowest - PRIORITY_STEP).orElse(PRIORITY_STEP);
        RuleDraft draft = new RuleDraft(label.substring(0, Math.min(label.length(), MAX_NAME_LENGTH)), priority,
                category.getId(), List.of(
                new RuleDraft.Condition(RuleField.LABEL, RuleOperator.EQUALS, label),
                new RuleDraft.Condition(RuleField.DIRECTION, RuleOperator.EQUALS, corrected.getDirection().name())));
        Rule rule = draft.toRule(category);
        Map<UUID, UUID> currentCategories = assignments.findAll().stream().collect(Collectors.toMap(
                TransactionCategory::getTransactionId, assignment -> assignment.getCategory().getId()));
        List<BankTransaction> matching = transactions.findAll().stream()
                .filter(transaction -> RuleMatcher.matches(rule, CategorizationInput.of(transaction)))
                .toList();
        long changing = matching.stream()
                .filter(transaction -> !category.getId().equals(currentCategories.get(transaction.getId())))
                .count();
        return Optional.of(new RuleProposal(draft, matching.size(), (int) changing));
    }
}
