package com.barry.budgetmanagement.consent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.barry.budgetmanagement.TestcontainersConfiguration;
import com.barry.budgetmanagement.account.Account;
import com.barry.budgetmanagement.account.AccountRepository;
import com.barry.budgetmanagement.account.BankConsent;
import com.barry.budgetmanagement.account.BankConsentRepository;
import com.barry.budgetmanagement.account.BankProvider;
import com.barry.budgetmanagement.account.ConsentStatus;
import com.barry.budgetmanagement.bank.BankConsentProvider;
import com.barry.budgetmanagement.bank.FetchedAccount;
import com.barry.budgetmanagement.bank.FetchedConsent;
import com.barry.budgetmanagement.consent.ConsentService.ConsentResult;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Consent flow against PostgreSQL, with a fake provider. All data is invented.
 */
@DataJpaTest
@Import({TestcontainersConfiguration.class, ConsentService.class, ConsentStates.class,
        ConsentServiceIntegrationTest.FakeProviderConfiguration.class})
@ActiveProfiles("test")
class ConsentServiceIntegrationTest {

    private static final Instant FIRST_END = Instant.parse("2030-07-14T09:59:00Z");
    private static final Instant SECOND_END = Instant.parse("2030-08-01T09:59:00Z");

    @Autowired
    ConsentService service;
    @Autowired
    FakeProvider provider;
    @Autowired
    BankConsentRepository consents;
    @Autowired
    AccountRepository accounts;

    @BeforeEach
    void reset() {
        provider.calls.clear();
    }

    @Test
    void recordsConsentAndCreatesAccount() {
        provider.next = consent("fake-session-1", FIRST_END, "fake-uid-1");

        ConsentResult result = service.complete("fake-code", stateFromStart());

        assertThat(result).isEqualTo(new ConsentResult(FIRST_END, 1));
        BankConsent consent = consents.findAll().getFirst();
        assertThat(consent.getExternalSessionId()).isEqualTo("fake-session-1");
        assertThat(consent.getValidUntil()).isEqualTo(FIRST_END);
        assertThat(consent.getStatus()).isEqualTo(ConsentStatus.ACTIVE);
        Account account = accounts.findByProviderAndExternalAccountKey(BankProvider.ENABLE_BANKING, "fake-hash")
                .orElseThrow();
        assertThat(account.getExternalAccountId()).isEqualTo("fake-uid-1");
        assertThat(account.getConsent().getId()).isEqualTo(consent.getId());
        assertThat(account.getMaskedIban()).isEqualTo("FR76 **** 1234");
    }

    @Test
    void renewalAttachesSameAccountAndKeepsPreviousConsentActive() {
        provider.next = consent("fake-session-1", FIRST_END, "fake-uid-1");
        service.complete("fake-code-1", stateFromStart());
        provider.next = consent("fake-session-2", SECOND_END, "fake-uid-2");

        service.complete("fake-code-2", stateFromStart());

        assertThat(accounts.findAll()).singleElement().satisfies(account -> {
            assertThat(account.getExternalAccountId()).isEqualTo("fake-uid-2");
            assertThat(account.getConsent().getExternalSessionId()).isEqualTo("fake-session-2");
        });
        assertThat(consents.findAll()).hasSize(2)
                .allSatisfy(consent -> assertThat(consent.getStatus()).isEqualTo(ConsentStatus.ACTIVE));
    }

    @Test
    void rejectsUnknownOrReusedStateWithoutCallingProvider() {
        provider.next = consent("fake-session-1", FIRST_END, "fake-uid-1");
        String state = stateFromStart();
        service.complete("fake-code", state);
        provider.calls.clear();

        assertThatThrownBy(() -> service.complete("fake-code", state))
                .isInstanceOf(InvalidConsentStateException.class);
        assertThatThrownBy(() -> service.complete("fake-code", "fake-forged-state"))
                .isInstanceOf(InvalidConsentStateException.class);
        assertThat(provider.calls).isEmpty();
        assertThat(consents.count()).isEqualTo(1);
    }

    private String stateFromStart() {
        URI url = service.start();
        assertThat(url.toString()).startsWith("https://bank.example.test/consent?state=");
        return url.getQuery().substring("state=".length());
    }

    private static FetchedConsent consent(String sessionId, Instant validUntil, String uid) {
        return new FetchedConsent(sessionId, "Fake Postal Bank", "FR", validUntil, List.of(FetchedAccount.builder()
                .externalAccountKey("fake-hash")
                .externalAccountId(uid)
                .currency("EUR")
                .displayName("Fake account")
                .maskedIban("FR76 **** 1234")
                .build()));
    }

    /**
     * Echoes the state in the bank URL, so that the test can send it back like the bank does.
     */
    static class FakeProvider implements BankConsentProvider {
        FetchedConsent next;
        final List<String> calls = new ArrayList<>();

        @Override
        public BankProvider provider() {
            return BankProvider.ENABLE_BANKING;
        }

        @Override
        public URI startConsent(String state) {
            return URI.create("https://bank.example.test/consent?state=" + state);
        }

        @Override
        public FetchedConsent completeConsent(String authorizationCode) {
            calls.add(authorizationCode);
            return next;
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeProviderConfiguration {
        @Bean
        FakeProvider fakeProvider() {
            return new FakeProvider();
        }

        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }
    }
}
