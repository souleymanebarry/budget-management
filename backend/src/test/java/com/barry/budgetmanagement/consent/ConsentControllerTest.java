package com.barry.budgetmanagement.consent;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.barry.budgetmanagement.bank.BankRejectedException;
import com.barry.budgetmanagement.bank.BankUnavailableException;
import com.barry.budgetmanagement.consent.ConsentService.ConsentResult;
import java.net.URI;
import java.time.Instant;
import lombok.SneakyThrows;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ConsentController.class)
@Import(ConsentMessages.class)
class ConsentControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ConsentService service;

    @Test
    @SneakyThrows
    void startRedirectsToBank() {
        when(service.start()).thenReturn(URI.create("https://bank.example.test/consent"));

        mvc.perform(get("/api/consents/start"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://bank.example.test/consent"));
    }

    @Test
    @SneakyThrows
    void startReportsUnreachableBank() {
        when(service.start()).thenThrow(new BankUnavailableException("fake outage", null));

        mvc.perform(get("/api/consents/start")).andExpect(status().isServiceUnavailable());
    }

    @Test
    @SneakyThrows
    void callbackRecordsConsent() {
        when(service.complete("fake-code", "fake-state"))
                .thenReturn(new ConsentResult(Instant.parse("2030-07-14T09:59:00Z"), 1));

        mvc.perform(get("/callback").param("code", "fake-code").param("state", "fake-state"))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        "Consentement enregistré : 1 compte rattaché, valable jusqu'au 14/07/2030."));
    }

    @Test
    @SneakyThrows
    void callbackShowsPluralAndParisDate() {
        // 23:30 UTC is already the next day in Paris.
        when(service.complete("fake-code", "fake-state"))
                .thenReturn(new ConsentResult(Instant.parse("2030-07-14T23:30:00Z"), 2));

        mvc.perform(get("/callback").param("code", "fake-code").param("state", "fake-state"))
                .andExpect(content().string(
                        "Consentement enregistré : 2 comptes rattachés, valable jusqu'au 15/07/2030."));
    }

    @Test
    @SneakyThrows
    void callbackFallsBackToFrenchForOtherLanguages() {
        when(service.complete("fake-code", "fake-state"))
                .thenReturn(new ConsentResult(Instant.parse("2030-07-14T09:59:00Z"), 0));

        mvc.perform(get("/callback").param("code", "fake-code").param("state", "fake-state")
                        .header("Accept-Language", "en-US"))
                .andExpect(content().string(
                        "Consentement enregistré : aucun compte rattaché, valable jusqu'au 14/07/2030."));
    }

    @Test
    @SneakyThrows
    void callbackReportsRefusalAtBankWithoutCompleting() {
        mvc.perform(get("/callback").param("error", "access_denied").param("state", "fake-state"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Consentement refusé ou annulé à la banque."
                        + " Recommencer depuis /api/consents/start."));

        verify(service, never()).complete(any(), any());
    }

    @Test
    @SneakyThrows
    void callbackRejectsInvalidState() {
        when(service.complete("fake-code", "fake-state")).thenThrow(new InvalidConsentStateException());

        mvc.perform(get("/callback").param("code", "fake-code").param("state", "fake-state"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @SneakyThrows
    void callbackReportsRefusedCode() {
        when(service.complete("fake-code", "fake-state")).thenThrow(new BankRejectedException("fake refusal", null));

        mvc.perform(get("/callback").param("code", "fake-code").param("state", "fake-state"))
                .andExpect(status().isBadGateway());
    }

    @Test
    void callbackLeavesUnexpectedFailuresToSpring() {
        when(service.complete("fake-code", "fake-state")).thenThrow(new IllegalStateException("fake bug"));

        // Not turned into "the bank refused": MockMvc rethrows it, a server answers 500.
        assertThatThrownBy(() -> mvc.perform(get("/callback").param("code", "fake-code").param("state", "fake-state")))
                .hasRootCauseInstanceOf(IllegalStateException.class);
    }
}
