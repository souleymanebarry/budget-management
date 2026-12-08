package com.barry.budgetmanagement.bank.enablebanking;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.badRequest;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.barry.budgetmanagement.bank.BankRejectedException;
import com.barry.budgetmanagement.bank.FetchedConsent;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * All responses are invented: no real account, session or identifier.
 */
class EnableBankingConsentProviderTest {

    @RegisterExtension
    static WireMockExtension api = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2030-01-15T10:00:00Z"), ZoneOffset.UTC);
    private static final String ACCOUNT = "00000000-0000-0000-0000-00000000000a";

    private EnableBankingClient client;
    private EnableBankingProperties properties;

    @BeforeEach
    void setUp() {
        properties = new EnableBankingProperties("fake-app-id", Path.of("unused"),
                URI.create("https://localhost:8443/callback"), URI.create(api.baseUrl()));
        var jwtFactory = new EnableBankingJwtFactory(properties, CLOCK) {
            @Override
            synchronized String token() {
                return "fake-token";
            }
        };
        client = new EnableBankingClient(properties, jwtFactory, CLOCK);
    }

    private EnableBankingConsentProvider provider(String bankName) {
        return new EnableBankingConsentProvider(client, properties,
                new EnableBankingAspspProperties(bankName, "FR", "personal"), CLOCK);
    }

    @Test
    void startsConsentForMaximumValidityOfMatchingBank() {
        stubBanks("""
                {"name": "Fake Postal Bank", "country": "FR", "maximum_consent_validity": 15552000},
                {"name": "Other Fake Bank", "country": "FR", "maximum_consent_validity": 7776000}
                """);
        api.stubFor(post("/auth").willReturn(okJson("""
                {"url": "https://bank.example.test/consent", "authorization_id": "fake-authorization"}
                """)));

        URI url = provider("postal bank").startConsent("fake-state");

        assertThat(url).isEqualTo(URI.create("https://bank.example.test/consent"));
        // 180 days minus one minute after 2030-01-15T10:00:00Z.
        api.verify(postRequestedFor(urlPathEqualTo("/auth")).withRequestBody(equalToJson("""
                {"access": {"valid_until": "2030-07-14T09:59:00Z"},
                 "aspsp": {"name": "Fake Postal Bank", "country": "FR"},
                 "state": "fake-state",
                 "redirect_url": "https://localhost:8443/callback",
                 "psu_type": "personal"}
                """)));
    }

    @Test
    void prefersExactNameOverFragment() {
        stubBanks("""
                {"name": "Fake Bank", "country": "FR", "maximum_consent_validity": 7776000},
                {"name": "Fake Bank Pro", "country": "FR", "maximum_consent_validity": 15552000}
                """);
        api.stubFor(post("/auth").willReturn(okJson("{\"url\": \"https://bank.example.test/consent\"}")));

        provider("Fake Bank").startConsent("fake-state");

        api.verify(postRequestedFor(urlPathEqualTo("/auth"))
                .withRequestBody(equalToJson("{\"aspsp\": {\"name\": \"Fake Bank\"}}", true, true)));
    }

    @Test
    void refusesAmbiguousOrUnknownBank() {
        stubBanks("""
                {"name": "Fake Bank North", "country": "FR"},
                {"name": "Fake Bank South", "country": "FR"}
                """);

        assertThatThrownBy(() -> provider("Fake Bank").startConsent("fake-state"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("2 bank(s)");
        assertThatThrownBy(() -> provider("Missing Bank").startConsent("fake-state"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("0 bank(s)");
    }

    @Test
    void completesConsentWithAccountsKeyedByIdentificationHash() {
        api.stubFor(post("/sessions").withRequestBody(equalToJson("{\"code\": \"fake-code\"}"))
                .willReturn(okJson("""
                        {"session_id": "fake-session",
                         "access": {"valid_until": "2030-07-14T09:59:00Z"},
                         "aspsp": {"name": "Fake Postal Bank", "country": "FR"},
                         "accounts": [
                           {"uid": "%s", "identification_hash": "fake-hash", "currency": "EUR",
                            "account_id": {"iban": "FR7600000000000000000001234"}, "product": "Fake account"},
                           {"uid": "fake-uid-without-hash", "currency": "EUR"}
                         ]}
                        """.formatted(ACCOUNT))));

        FetchedConsent consent = provider("postal bank").completeConsent("fake-code");

        assertThat(consent.externalSessionId()).isEqualTo("fake-session");
        assertThat(consent.bankName()).isEqualTo("Fake Postal Bank");
        assertThat(consent.bankCountry()).isEqualTo("FR");
        assertThat(consent.validUntil()).isEqualTo(Instant.parse("2030-07-14T09:59:00Z"));
        assertThat(consent.accounts()).singleElement().satisfies(account -> {
            assertThat(account.externalAccountKey()).isEqualTo("fake-hash");
            assertThat(account.externalAccountId()).isEqualTo(ACCOUNT);
            assertThat(account.maskedIban()).isEqualTo("FR76 **** 1234");
        });
    }

    @Test
    void fallsBackToConfiguredBankWhenSessionHasNone() {
        api.stubFor(post("/sessions").willReturn(okJson("""
                {"session_id": "fake-session", "access": {"valid_until": "2030-07-14T09:59:00Z"}, "accounts": []}
                """)));

        FetchedConsent consent = provider("Banque Postale").completeConsent("fake-code");

        assertThat(consent.bankName()).isEqualTo("Banque Postale");
        assertThat(consent.accounts()).isEmpty();
    }

    @Test
    void reportsRefusedCode() {
        api.stubFor(post("/sessions").willReturn(badRequest()));

        assertThatThrownBy(() -> provider("Fake Bank").completeConsent("fake-code"))
                .isInstanceOf(BankRejectedException.class)
                .hasMessageContaining("HTTP 400");
    }

    private static void stubBanks(String banks) {
        api.stubFor(get(urlPathEqualTo("/aspsps")).withQueryParam("country", equalTo("FR"))
                .willReturn(okJson("{\"aspsps\": [" + banks + "]}")));
    }
}
