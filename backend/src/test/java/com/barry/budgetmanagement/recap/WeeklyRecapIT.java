package com.barry.budgetmanagement.recap;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.barry.budgetmanagement.AbstractIntegrationTest;
import lombok.SneakyThrows;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Weekly recap computed from the dataset of data-it.sql, through the whole application.
 */
class WeeklyRecapIT extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Test
    @SneakyThrows
    void previousWeekIsTheReferenceWeekOfTheDataset() {
        mvc.perform(get("/api/recaps/weekly"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.week.monday").value("2030-03-04"))
                .andExpect(jsonPath("$.week.sunday").value("2030-03-10"));
    }

    @Test
    @SneakyThrows
    void splitsSectionsAndExcludesTransfersIncomeAndPending() {
        mvc.perform(get("/api/recaps/weekly").param("week", "2030-03-04"))
                .andExpect(status().isOk())
                // Courses 42.10 + Restaurants 23.00 + uncategorized 12.50.
                .andExpect(jsonPath("$.variable.total").value(77.60))
                .andExpect(jsonPath("$.variable.categories[0].name").value("Courses"))
                .andExpect(jsonPath("$.variable.categories[1].name").value("Restaurants"))
                .andExpect(jsonPath("$.topCategory.name").value("Courses"))
                .andExpect(jsonPath("$.uncategorized.amount").value(12.50))
                .andExpect(jsonPath("$.uncategorized.count").value(1))
                .andExpect(jsonPath("$.fixedCharges.total").value(650.00))
                .andExpect(jsonPath("$.subscriptions.total").value(0))
                // Internal transfer, income, pending and the week before are left out.
                .andExpect(jsonPath("$.total").value(727.60));
    }

    @Test
    @SneakyThrows
    void weekBeforeHasOnlyItsOwnTransaction() {
        mvc.perform(get("/api/recaps/weekly").param("week", "2030-02-25"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(99.00))
                .andExpect(jsonPath("$.topCategory.name").value("Courses"));
    }
}
