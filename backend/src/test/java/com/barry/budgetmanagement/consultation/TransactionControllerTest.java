package com.barry.budgetmanagement.consultation;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.barry.budgetmanagement.categorization.CategorizationOrigin;
import com.barry.budgetmanagement.categorization.CategoryKind;
import com.barry.budgetmanagement.transaction.Direction;
import com.barry.budgetmanagement.transaction.TransactionStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.SneakyThrows;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

// The consent advice needs beans outside this slice.
@WebMvcTest(value = TransactionController.class, excludeFilters = @ComponentScan.Filter(type = FilterType.REGEX,
        pattern = "com\\.barry\\.budgetmanagement\\.consent\\..*"))
class TransactionControllerTest {

    private static final UUID CATEGORY = UUID.fromString("00000000-0000-7000-8000-000000000002");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    TransactionQueryService queries;

    @Test
    @SneakyThrows
    void listsTransactionsWithCategoryAndPage() {
        TransactionView view = new TransactionView(UUID.fromString("00000000-0000-7000-8000-000000000001"),
                UUID.fromString("00000000-0000-7000-8000-000000000003"), LocalDate.parse("2030-03-10"),
                Direction.DEBIT, new BigDecimal("12.30"), "EUR", "ACHAT CB FAKE SHOP", "ACHAT CB",
                TransactionStatus.BOOKED, new TransactionView.CategoryView(CATEGORY, "Fake groceries",
                CategoryKind.STANDARD, CategorizationOrigin.RULE));
        when(queries.find(any(), eq(1), eq(10))).thenReturn(new PageImpl<>(List.of(view), PageRequest.of(1, 10), 11));

        mvc.perform(get("/api/transactions").param("page", "1").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].label").value("ACHAT CB FAKE SHOP"))
                .andExpect(jsonPath("$.content[0].amount").value(12.30))
                .andExpect(jsonPath("$.content[0].category.name").value("Fake groceries"))
                .andExpect(jsonPath("$.content[0].category.origin").value("RULE"))
                .andExpect(jsonPath("$.content[0].rawPayload").doesNotExist())
                .andExpect(jsonPath("$.page.totalElements").value(11))
                .andExpect(jsonPath("$.page.number").value(1));
    }

    @Test
    @SneakyThrows
    void passesTheFilters() {
        when(queries.find(any(), anyInt(), anyInt())).thenReturn(new PageImpl<>(List.of()));

        mvc.perform(get("/api/transactions").param("from", "2030-03-01").param("to", "2030-03-31")
                        .param("categoryId", CATEGORY.toString()).param("status", "BOOKED"))
                .andExpect(status().isOk());

        verify(queries).find(new TransactionFilter(LocalDate.parse("2030-03-01"), LocalDate.parse("2030-03-31"),
                CATEGORY, null, TransactionStatus.BOOKED), 0, 50);
    }

    @Test
    @SneakyThrows
    void contradictoryFiltersAre400ProblemDetail() {
        mvc.perform(get("/api/transactions").param("categoryId", CATEGORY.toString()).param("uncategorized", "true"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        mvc.perform(get("/api/transactions").param("from", "2030-03-31").param("to", "2030-03-01"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(queries);
    }

    @Test
    @SneakyThrows
    void invalidParametersAre400ProblemDetail() {
        mvc.perform(get("/api/transactions").param("size", "500"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        mvc.perform(get("/api/transactions").param("from", "10/03/2030"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        mvc.perform(get("/api/transactions").param("status", "UNKNOWN"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(queries);
    }
}
