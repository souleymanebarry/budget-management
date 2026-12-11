package com.barry.budgetmanagement.consultation;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.barry.budgetmanagement.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Transaction list read from the dataset of data-it.sql, through the whole application.
 */
class TransactionApiIT extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Test
    void listsAllTransactionsMostRecentFirstWithTheirCategory() throws Exception {
        mvc.perform(get("/api/transactions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(8))
                .andExpect(jsonPath("$.content[0].status").value("PENDING"))
                .andExpect(jsonPath("$.content[0].category").doesNotExist())
                .andExpect(jsonPath("$.content[7].label").value("ACHAT CB FAKE MARKET"))
                .andExpect(jsonPath("$.content[7].category.name").value("Courses"))
                .andExpect(jsonPath("$.content[7].category.origin").value("RULE"));
    }

    @Test
    void listsUncategorizedBookedTransactions() throws Exception {
        mvc.perform(get("/api/transactions").param("uncategorized", "true").param("status", "BOOKED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].label").value("ACHAT CB FAKE KIOSK"));
    }
}
