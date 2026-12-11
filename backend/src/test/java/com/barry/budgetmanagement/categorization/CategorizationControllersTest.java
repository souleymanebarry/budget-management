package com.barry.budgetmanagement.categorization;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.SneakyThrows;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

// The consent advice needs beans outside this slice.
@WebMvcTest(value = {TransactionCategoryController.class, RuleController.class, CategoryController.class},
        excludeFilters = @ComponentScan.Filter(type = FilterType.REGEX,
                pattern = "com\\.barry\\.budgetmanagement\\.consent\\..*"))
class CategorizationControllersTest {

    private static final UUID TRANSACTION = UUID.fromString("00000000-0000-7000-8000-000000000001");
    private static final UUID CATEGORY = UUID.fromString("00000000-0000-7000-8000-000000000002");
    private static final String CORRECTION = "{\"categoryId\": \"" + CATEGORY + "\"}";
    private static final String RULE = """
            {"name": "Fake shop", "priority": 10, "categoryId": "%s",
             "conditions": [{"field": "LABEL", "operator": "EQUALS", "value": "ACHAT CB FAKE SHOP"}]}
            """.formatted(CATEGORY);

    @Autowired
    MockMvc mvc;

    @MockitoBean
    CorrectionService corrections;
    @MockitoBean
    CategorizationService categorization;
    @MockitoBean
    RuleRepository rules;
    @MockitoBean
    CategoryRepository categories;

    @Test
    @SneakyThrows
    void correctionAnswersProposedRule() {
        RuleDraft draft = new RuleDraft("ACHAT CB FAKE SHOP", 10, CATEGORY,
                List.of(new RuleDraft.Condition(RuleField.LABEL, RuleOperator.EQUALS, "ACHAT CB FAKE SHOP")));
        when(corrections.correct(TRANSACTION, CATEGORY)).thenReturn(Optional.of(new RuleProposal(draft, 3, 2)));

        mvc.perform(put("/api/transactions/{id}/category", TRANSACTION)
                        .contentType(MediaType.APPLICATION_JSON).content(CORRECTION))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.proposedRule.rule.priority").value(10))
                .andExpect(jsonPath("$.proposedRule.rule.conditions[0].field").value("LABEL"))
                .andExpect(jsonPath("$.proposedRule.matching").value(3))
                .andExpect(jsonPath("$.proposedRule.changing").value(2));
    }

    @Test
    @SneakyThrows
    void correctionWithoutProposal() {
        when(corrections.correct(TRANSACTION, CATEGORY)).thenReturn(Optional.empty());

        mvc.perform(put("/api/transactions/{id}/category", TRANSACTION)
                        .contentType(MediaType.APPLICATION_JSON).content(CORRECTION))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.proposedRule").isEmpty());
    }

    @Test
    @SneakyThrows
    void correctionOfMissingTransactionIs404() {
        when(corrections.correct(TRANSACTION, CATEGORY))
                .thenThrow(new CategorizationNotFoundException("Transaction", TRANSACTION));

        mvc.perform(put("/api/transactions/{id}/category", TRANSACTION)
                        .contentType(MediaType.APPLICATION_JSON).content(CORRECTION))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @SneakyThrows
    void correctionOfPendingTransactionIs409() {
        when(corrections.correct(TRANSACTION, CATEGORY))
                .thenThrow(new TransactionNotCorrectableException("Transaction PENDING"));

        mvc.perform(put("/api/transactions/{id}/category", TRANSACTION)
                        .contentType(MediaType.APPLICATION_JSON).content(CORRECTION))
                .andExpect(status().isConflict());
    }

    @Test
    @SneakyThrows
    void correctionWithoutCategoryIs400() {
        mvc.perform(put("/api/transactions/{id}/category", TRANSACTION)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(corrections);
    }

    @Test
    @SneakyThrows
    void removingCorrectionIs204() {
        mvc.perform(delete("/api/transactions/{id}/category", TRANSACTION))
                .andExpect(status().isNoContent());
        verify(corrections).uncorrect(TRANSACTION);
    }

    @Test
    @SneakyThrows
    void removingCorrectionOfMissingTransactionIs404() {
        doThrow(new CategorizationNotFoundException("Transaction", TRANSACTION)).when(corrections).uncorrect(TRANSACTION);

        mvc.perform(delete("/api/transactions/{id}/category", TRANSACTION))
                .andExpect(status().isNotFound());
    }

    @Test
    @SneakyThrows
    void ruleCreationIs201WithLocation() {
        Rule rule = mock(Rule.class);
        Category category = mock(Category.class);
        UUID ruleId = UUID.fromString("00000000-0000-7000-8000-000000000003");
        when(category.getId()).thenReturn(CATEGORY);
        when(rule.getId()).thenReturn(ruleId);
        when(rule.getName()).thenReturn("Fake shop");
        when(rule.getPriority()).thenReturn(10);
        when(rule.getCategory()).thenReturn(category);
        when(rule.isEnabled()).thenReturn(true);
        when(rule.getConditions()).thenReturn(List.of());
        when(categorization.createRule(any())).thenReturn(rule);

        mvc.perform(post("/api/rules").contentType(MediaType.APPLICATION_JSON).content(RULE))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/rules/" + ruleId))
                .andExpect(jsonPath("$.id").value(ruleId.toString()))
                .andExpect(jsonPath("$.categoryId").value(CATEGORY.toString()));
        verify(categorization).createRule(new RuleDraft("Fake shop", 10, CATEGORY,
                List.of(new RuleDraft.Condition(RuleField.LABEL, RuleOperator.EQUALS, "ACHAT CB FAKE SHOP"))));
    }

    @Test
    @SneakyThrows
    void invalidRuleIs400() {
        when(categorization.createRule(any())).thenThrow(new InvalidRuleException("AMOUNT does not support CONTAINS",
                new IllegalArgumentException()));

        mvc.perform(post("/api/rules").contentType(MediaType.APPLICATION_JSON).content(RULE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("AMOUNT does not support CONTAINS"));
    }

    @Test
    @SneakyThrows
    void ruleWithoutConditionIs400() {
        mvc.perform(post("/api/rules").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Fake\", \"priority\": 10, \"categoryId\": \"" + CATEGORY
                                + "\", \"conditions\": []}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(categorization);
    }

    @Test
    @SneakyThrows
    void ruleOnMissingCategoryIs404() {
        when(categorization.createRule(any())).thenThrow(new CategorizationNotFoundException("Category", CATEGORY));

        mvc.perform(post("/api/rules").contentType(MediaType.APPLICATION_JSON).content(RULE))
                .andExpect(status().isNotFound());
    }

    @Test
    @SneakyThrows
    void listsRulesInEvaluationOrder() {
        Category category = Category.builder().name("Fake shopping").kind(CategoryKind.STANDARD).build();
        Rule first = Rule.builder().name("Fake first").priority(5).category(category).build()
                .addCondition(RuleField.LABEL, RuleOperator.CONTAINS, "FAKE SHOP");
        Rule second = Rule.builder().name("Fake second").priority(10).category(category).build()
                .addCondition(RuleField.DIRECTION, RuleOperator.EQUALS, "DEBIT");
        second.disable();
        when(rules.findAllByOrderByPriorityAscCreatedAtAscIdAsc()).thenReturn(List.of(first, second));

        mvc.perform(get("/api/rules"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Fake first"))
                .andExpect(jsonPath("$[0].conditions[0].value").value("FAKE SHOP"))
                .andExpect(jsonPath("$[1].enabled").value(false));
    }

    @Test
    @SneakyThrows
    void listsCategories() {
        UUID parent = UUID.fromString("00000000-0000-7000-8000-000000000004");
        when(categories.findAllSummaries()).thenReturn(List.of(
                new CategorySummary(parent, "Fake parent", CategoryKind.STANDARD, null),
                new CategorySummary(CATEGORY, "Fake child", CategoryKind.FIXED_CHARGE, parent)));

        mvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].parentId").isEmpty())
                .andExpect(jsonPath("$[1].kind").value("FIXED_CHARGE"))
                .andExpect(jsonPath("$[1].parentId").value(parent.toString()));
    }
}
