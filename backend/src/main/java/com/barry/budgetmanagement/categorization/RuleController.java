package com.barry.budgetmanagement.categorization;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Categorization rules: listing, and creation of a rule proposed after a correction or written by hand.
 * Changing and deleting them come with the rule management screen.
 */
@RestController
@RequestMapping("/api/rules")
class RuleController {

    private final CategorizationService categorization;
    private final RuleRepository rules;

    RuleController(CategorizationService categorization, RuleRepository rules) {
        this.categorization = categorization;
        this.rules = rules;
    }

    /**
     * @return every rule, disabled ones included, in evaluation order
     */
    @GetMapping
    List<RuleView> list() {
        return rules.findAllByOrderByPriorityAscCreatedAtAscIdAsc().stream().map(RuleView::of).toList();
    }

    /**
     * Creates a rule and applies it to the whole history; manual corrections are kept.
     *
     * @return 201 with the rule, 400 if it has no condition or one could not be evaluated, 404 if the category
     * does not exist
     */
    @PostMapping
    ResponseEntity<RuleView> create(@Valid @RequestBody RuleDraftRequest request) {
        Rule rule = categorization.createRule(new RuleDraft(request.name(), request.priority(), request.categoryId(),
                request.conditions().stream()
                        .map(condition -> new RuleDraft.Condition(condition.field(),
                                condition.operator(),
                                condition.value()))
                        .toList()));
        return ResponseEntity.created(URI.create("/api/rules/" + rule.getId())).body(RuleView.of(rule));
    }

    record RuleDraftRequest(@NotBlank @Size(max = 100) String name, int priority, @NotNull UUID categoryId,
                            @NotEmpty List<@Valid @NotNull ConditionRequest> conditions) {
    }

    record ConditionRequest(@NotNull RuleField field, @NotNull RuleOperator operator,
                            @NotNull @Size(max = 255) String value) {
    }

    record RuleView(UUID id, String name, int priority, UUID categoryId, boolean enabled,
                    List<RuleDraft.Condition> conditions) {

        static RuleView of(Rule rule) {
            return new RuleView(rule.getId(), rule.getName(), rule.getPriority(), rule.getCategory().getId(),
                    rule.isEnabled(), rule.getConditions().stream()
                    .map(condition -> new RuleDraft.Condition(condition.getField(), condition.getOperator(),
                            condition.getValue()))
                    .toList());
        }
    }
}
