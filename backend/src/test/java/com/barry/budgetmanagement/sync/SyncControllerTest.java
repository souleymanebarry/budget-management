package com.barry.budgetmanagement.sync;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import lombok.SneakyThrows;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RestControllerAdvice;

// The consent advice needs beans outside this slice; the sync has no advice of its own.
@WebMvcTest(value = SyncController.class, excludeFilters = @ComponentScan.Filter(type = FilterType.ANNOTATION,
        classes = RestControllerAdvice.class))
class SyncControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    SyncService service;
    @MockitoBean
    SyncRunRepository runs;

    @Test
    @SneakyThrows
    void refreshReturnsStateOfEachSync() {
        SyncRun run = mock(SyncRun.class);
        when(run.getId()).thenReturn(UUID.fromString("00000000-0000-7000-8000-000000000001"));
        when(run.getStatus()).thenReturn(SyncStatus.SUCCESS);
        when(run.getStartedAt()).thenReturn(Instant.parse("2030-03-10T10:00:00Z"));
        when(run.getFinishedAt()).thenReturn(Instant.parse("2030-03-10T10:00:02Z"));
        when(run.getFetchedCount()).thenReturn(4);
        when(run.getInsertedCount()).thenReturn(2);
        when(run.getReplacedPendingCount()).thenReturn(1);
        when(service.syncAll(SyncTrigger.MANUAL)).thenReturn(new SyncOutcome(List.of(run), 0));

        mvc.perform(post("/api/sync"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.runs[0].status").value("SUCCESS"))
                .andExpect(jsonPath("$.runs[0].startedAt").value("2030-03-10T10:00:00Z"))
                .andExpect(jsonPath("$.runs[0].inserted").value(2))
                .andExpect(jsonPath("$.alreadyRunning").value(0));
    }

    @Test
    @SneakyThrows
    void refreshReportsSyncAlreadyRunning() {
        when(service.syncAll(SyncTrigger.MANUAL)).thenReturn(new SyncOutcome(List.of(), 1));

        mvc.perform(post("/api/sync"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.alreadyRunning").value(1));
    }

    @Test
    @SneakyThrows
    void refreshWithoutAccountIsNotAConflict() {
        when(service.syncAll(SyncTrigger.MANUAL)).thenReturn(new SyncOutcome(List.of(), 0));

        mvc.perform(post("/api/sync")).andExpect(status().isOk());
    }

    @Test
    @SneakyThrows
    void syncsGivesLastSuccessPerAccountAndRecentRuns() {
        UUID account = UUID.fromString("00000000-0000-7000-8000-000000000002");
        SyncRun run = mock(SyncRun.class);
        when(run.getStatus()).thenReturn(SyncStatus.FAILED);
        when(run.getErrorMessage()).thenReturn("Bank unavailable");
        when(runs.findLastSuccessPerAccount())
                .thenReturn(List.of(new LastSuccess(account, Instant.parse("2030-03-10T06:00:02Z"))));
        when(runs.findTop20ByOrderByStartedAtDesc()).thenReturn(List.of(run));

        mvc.perform(get("/api/syncs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastSuccess[0].accountId").value(account.toString()))
                .andExpect(jsonPath("$.lastSuccess[0].finishedAt").value("2030-03-10T06:00:02Z"))
                .andExpect(jsonPath("$.recent[0].status").value("FAILED"))
                .andExpect(jsonPath("$.recent[0].error").value("Bank unavailable"));
    }
}
