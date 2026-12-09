package com.barry.budgetmanagement.categorization;

import com.barry.budgetmanagement.account.Account;
import com.barry.budgetmanagement.account.AccountRepository;
import com.barry.budgetmanagement.transaction.BankTransaction;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Assigns categories to transactions with the rules. Manual corrections are never touched: rules only fill
 * transactions without category, and a replay only removes what rules assigned.
 */
@Log4j2
@Service
@RequiredArgsConstructor
public class CategorizationService {

    private final RuleRepository rules;
    private final CategoryRepository categories;
    private final TransactionCategoryRepository assignments;
    private final AccountRepository accounts;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    /**
     * Applies the enabled rules to the transactions of an account that have no category yet, and announces
     * them with {@link TransactionsCategorized} after commit.
     *
     * @return the number of transactions categorized
     */
    @Transactional
    public int categorizeUncategorized(UUID accountId) {
        return categorize(accountId, rules.findByEnabledTrueOrderByPriorityAscCreatedAtAscIdAsc());
    }

    /**
     * Replays the rules on the whole history, after a change of the rules: what rules assigned is computed
     * again, manual corrections are kept.
     *
     * @return the number of transactions categorized
     */
    @Transactional
    public int replay() {
        int removed = assignments.deleteAllAssignedByRules();
        int categorized = categorizeAll();
        log.info("Rules replayed: {} assignment(s) removed, {} transaction(s) categorized", removed, categorized);
        return categorized;
    }

    /**
     * Deletes a rule. What it assigned is removed, then categorized again with the other rules: an assignment
     * by rule can always be computed again, so it is not turned into a manual one.
     */
    @Transactional
    public void deleteRule(UUID ruleId) {
        int removed = assignments.deleteAllAssignedBy(ruleId);
        rules.deleteById(ruleId);
        rules.flush();
        int categorized = categorizeAll();
        log.info("Rule deleted: {} assignment(s) removed, {} transaction(s) categorized again", removed, categorized);
    }

    /**
     * Creates a rule, then replays the rules so that it applies to the whole history. Manual corrections are
     * kept.
     *
     * @return the stored rule
     * @throws CategorizationNotFoundException if the category does not exist
     * @throws InvalidRuleException            if the rule has no condition or one could not be evaluated
     */
    @Transactional
    public Rule createRule(RuleDraft draft) {
        Category category = categories.findById(draft.categoryId())
                .orElseThrow(() -> new CategorizationNotFoundException("Category", draft.categoryId()));
        Rule rule;
        try {
            rule = draft.toRule(category);
        } catch (IllegalArgumentException e) {
            throw new InvalidRuleException(e.getMessage(), e);
        }
        Rule stored = rules.saveAndFlush(rule);
        replay();
        return stored;
    }

    private int categorizeAll() {
        List<Rule> ordered = rules.findByEnabledTrueOrderByPriorityAscCreatedAtAscIdAsc();
        int categorized = 0;
        for (Account account : accounts.findAll()) {
            categorized += categorize(account.getId(), ordered);
        }
        return categorized;
    }

    private int categorize(UUID accountId, List<Rule> ordered) {
        if (ordered.isEmpty()) {
            return 0;
        }
        Instant now = clock.instant();
        List<UUID> categorized = new ArrayList<>();
        for (BankTransaction transaction : assignments.findUncategorized(accountId)) {
            RuleMatcher.firstMatch(ordered, CategorizationInput.of(transaction)).ifPresent(rule -> {
                assignments.save(TransactionCategory.byRule(transaction, rule, now));
                categorized.add(transaction.getId());
            });
        }
        if (!categorized.isEmpty()) {
            events.publishEvent(new TransactionsCategorized(accountId, categorized));
        }
        return categorized.size();
    }
}
