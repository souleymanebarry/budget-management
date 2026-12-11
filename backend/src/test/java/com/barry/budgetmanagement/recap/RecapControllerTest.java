package com.barry.budgetmanagement.recap;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.mail.MailSendException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

// The consent advice needs beans outside this slice.
@WebMvcTest(value = RecapController.class, excludeFilters = @ComponentScan.Filter(type = FilterType.REGEX,
        pattern = "com\\.barry\\.budgetmanagement\\.consent\\..*"))
class RecapControllerTest {

    private static final RecapWeek WEEK = RecapWeek.startingOn(LocalDate.parse("2030-03-04"));

    @Autowired
    MockMvc mvc;

    @MockitoBean
    WeeklyRecapService recaps;

    @Test
    @SneakyThrows
    void previewsTheLastCompleteWeekByDefault() {
        when(recaps.previous()).thenReturn(WEEK);
        when(recaps.of(WEEK)).thenReturn(recap());

        mvc.perform(get("/api/recaps/weekly"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.week.monday").value("2030-03-04"))
                .andExpect(jsonPath("$.week.sunday").value("2030-03-10"))
                .andExpect(jsonPath("$.total").value(42.00))
                .andExpect(jsonPath("$.topCategory.name").value("Fake groceries"))
                .andExpect(jsonPath("$.variable.categories[0].amount").value(42.00))
                .andExpect(jsonPath("$.uncategorized.count").value(0));
    }

    @Test
    @SneakyThrows
    void previewsTheGivenWeek() {
        when(recaps.of(WEEK)).thenReturn(recap());

        mvc.perform(get("/api/recaps/weekly").param("week", "2030-03-04"))
                .andExpect(status().isOk());

        verify(recaps).of(WEEK);
    }

    @Test
    @SneakyThrows
    void weekNotStartingOnAMondayIs400ProblemDetail() {
        mvc.perform(get("/api/recaps/weekly").param("week", "2030-03-05"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mvc.perform(post("/api/recaps/weekly/send").param("week", "2030-03-05"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(recaps);
    }

    @Test
    @SneakyThrows
    void sendsTheRecapAndReturnsIt() {
        when(recaps.previous()).thenReturn(WEEK);
        when(recaps.send(WEEK)).thenReturn(recap());

        mvc.perform(post("/api/recaps/weekly/send"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(42.00));

        verify(recaps).send(WEEK);
    }

    @Test
    @SneakyThrows
    void mailServerFailureIs503ProblemDetail() {
        when(recaps.send(any())).thenThrow(new MailSendException("connection refused"));

        mvc.perform(post("/api/recaps/weekly/send").param("week", "2030-03-04"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));
    }

    private static WeeklyRecap recap() {
        WeeklyRecap.CategorySpending groceries = new WeeklyRecap.CategorySpending(
                UUID.fromString("00000000-0000-7000-8000-000000000001"), "Fake groceries", new BigDecimal("42.00"));
        WeeklyRecap.Section empty = new WeeklyRecap.Section(BigDecimal.ZERO, List.of());
        return new WeeklyRecap(WEEK, new WeeklyRecap.Section(new BigDecimal("42.00"), List.of(groceries)), empty,
                empty, new WeeklyRecap.Uncategorized(BigDecimal.ZERO, 0), groceries, new BigDecimal("42.00"));
    }
}
