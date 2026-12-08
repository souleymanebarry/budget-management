package com.barry.budgetmanagement.bank.enablebanking;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.barry.budgetmanagement.bank.BankConsentExpiredException;
import com.barry.budgetmanagement.bank.BankRateLimitedException;
import com.barry.budgetmanagement.bank.BankUnavailableException;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.Access;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.AspspReference;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.AuthRequest;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.RawTransaction;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.TransactionResource;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * All responses are invented: no real account, amount, label or identifier.
 */
class EnableBankingClientTest {

    @RegisterExtension
    static WireMockExtension api = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2030-01-15T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate FROM = LocalDate.of(2030, 1, 8);
    private static final String ACCOUNT = "00000000-0000-0000-0000-00000000000a";
    private static final String TRANSACTIONS = "/accounts/" + ACCOUNT + "/transactions";

    private EnableBankingClient client;

    @BeforeEach
    void setUp() {
        var properties = new EnableBankingProperties("fake-app-id", Path.of("unused"),
                URI.create("https://localhost:8443/callback"), URI.create(api.baseUrl()));
        var jwtFactory = new EnableBankingJwtFactory(properties, CLOCK) {
            @Override
            synchronized String token() {
                return "fake-token";
            }
        };
        client = new EnableBankingClient(properties, jwtFactory, CLOCK);
    }

    @Test
    void followsContinuationKeyAcrossPages() {
        api.stubFor(get(urlPathEqualTo(TRANSACTIONS)).withQueryParam("continuation_key", absent())
                .willReturn(okJson("""
                        {"transactions": [%s], "continuation_key": "fake-key-1"}
                        """.formatted(transaction("REF-1", "BOOK")))));
        api.stubFor(get(urlPathEqualTo(TRANSACTIONS)).withQueryParam("continuation_key", equalTo("fake-key-1"))
                .willReturn(okJson("""
                        {"transactions": [%s, %s], "continuation_key": null}
                        """.formatted(transaction("REF-2", "BOOK"), transaction(null, "PDNG")))));

        List<RawTransaction> transactions = client.transactions(ACCOUNT, FROM, null);

        assertThat(transactions).extracting(transaction -> transaction.data().entryReference())
                .containsExactly("REF-1", "REF-2", null);
        api.verify(2, getRequestedFor(urlPathEqualTo(TRANSACTIONS))
                .withQueryParam("date_from", equalTo("2030-01-08"))
                .withHeader("Authorization", equalTo("Bearer fake-token")));
    }

    @Test
    void mapsTransactionFields() {
        api.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(okJson("""
                {"transactions": [%s]}
                """.formatted(transaction("REF-1", "BOOK")))));

        TransactionResource transaction = client.transactions(ACCOUNT, FROM, null).getFirst().data();

        assertThat(transaction.status()).isEqualTo("BOOK");
        assertThat(transaction.creditDebitIndicator()).isEqualTo("DBIT");
        assertThat(transaction.transactionAmount().amount()).isEqualByComparingTo(new BigDecimal("12.34"));
        assertThat(transaction.transactionAmount().currency()).isEqualTo("EUR");
        assertThat(transaction.bookingDate()).isEqualTo(LocalDate.of(2030, 1, 10));
        assertThat(transaction.remittanceInformation()).containsExactly("ACHAT CB FAKE SHOP", "10.01.30 CARTE 0000");
    }

    @Test
    void keepsRawJsonOfEachTransaction() {
        api.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(okJson("""
                {"transactions": [{"entry_reference": "REF-1", "status": "BOOK", "unknown_field": "kept"}]}
                """)));

        RawTransaction transaction = client.transactions(ACCOUNT, FROM, null).getFirst();

        assertThat(transaction.data().entryReference()).isEqualTo("REF-1");
        assertThat(transaction.json()).isEqualToIgnoringWhitespace(
                "{\"entry_reference\":\"REF-1\",\"status\":\"BOOK\",\"unknown_field\":\"kept\"}");
    }

    @Test
    void readsAccountsOfSession() {
        api.stubFor(get("/sessions/fake-session").willReturn(okJson("""
                {"accounts": ["%s"], "access": {"valid_until": "2030-07-14T10:00:00Z"}, "status": "AUTHORIZED"}
                """.formatted(ACCOUNT))));

        assertThat(client.sessionAccounts("fake-session")).containsExactly(ACCOUNT);
    }

    @Test
    void movesStartDateForwardToMaximumHistory() {
        api.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(okJson("{\"transactions\": []}")));

        client.transactions(ACCOUNT, LocalDate.of(2020, 1, 1), LocalDate.of(2030, 1, 15));

        api.verify(getRequestedFor(urlPathEqualTo(TRANSACTIONS))
                .withQueryParam("date_from", equalTo("2029-10-17"))
                .withQueryParam("date_to", equalTo("2030-01-15")));
    }

    @Test
    void translatesWrongTransactionsPeriod() {
        stubTransactionsError(422, "WRONG_TRANSACTIONS_PERIOD");

        assertThatThrownBy(() -> client.transactions(ACCOUNT, FROM, null))
                .isInstanceOfSatisfying(EnableBankingApiException.class, e -> {
                    assertThat(e.isWrongTransactionsPeriod()).isTrue();
                    assertThat(e.status()).isEqualTo(422);
                })
                .hasMessage("Enable Banking GET /accounts/{uid}/transactions failed: HTTP 422 WRONG_TRANSACTIONS_PERIOD");
    }

    @Test
    void translatesRateLimit() {
        stubTransactionsError(429, "ASPSP_RATE_LIMIT_EXCEEDED");

        assertThatThrownBy(() -> client.transactions(ACCOUNT, FROM, null))
                .isInstanceOf(BankRateLimitedException.class)
                .hasMessageNotContaining(ACCOUNT);
    }

    @Test
    void translatesExpiredSession() {
        stubTransactionsError(401, "EXPIRED_SESSION");

        assertThatThrownBy(() -> client.transactions(ACCOUNT, FROM, null))
                .isInstanceOf(BankConsentExpiredException.class);
    }

    @Test
    void translatesServerErrorAndNoResponse() {
        stubTransactionsError(500, "ASPSP_ERROR");
        assertThatThrownBy(() -> client.transactions(ACCOUNT, FROM, null))
                .isInstanceOf(BankUnavailableException.class);

        api.stubFor(get(urlPathEqualTo(TRANSACTIONS))
                .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
        assertThatThrownBy(() -> client.transactions(ACCOUNT, FROM, null))
                .isInstanceOf(BankUnavailableException.class);
    }

    @ParameterizedTest
    @CsvSource({
            "400, ASPSP_RATE_LIMIT_EXCEEDED, com.barry.budgetmanagement.bank.BankRateLimitedException",
            "401, REVOKED_SESSION, com.barry.budgetmanagement.bank.BankConsentExpiredException",
            "401, CLOSED_SESSION, com.barry.budgetmanagement.bank.BankConsentExpiredException",
            "408, '', com.barry.budgetmanagement.bank.BankUnavailableException",
            "422, ASPSP_TIMEOUT, com.barry.budgetmanagement.bank.BankUnavailableException",
            "401, '', com.barry.budgetmanagement.bank.enablebanking.EnableBankingApiException",
            "404, ACCOUNT_DOES_NOT_EXIST, com.barry.budgetmanagement.bank.enablebanking.EnableBankingApiException",
            "422, WRONG_REQUEST_PARAMETERS, com.barry.budgetmanagement.bank.enablebanking.EnableBankingApiException"
    })
    void translatesErrorByStatusOrCode(int status, String error, Class<? extends RuntimeException> expected) {
        if (error.isEmpty()) {
            // As observed on the real API for an expired or missing JWT: no "error" field.
            api.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(aResponse()
                    .withStatus(status)
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"message\": \"Fake error\", \"code\": %d}".formatted(status))));
        } else {
            stubTransactionsError(status, error);
        }

        assertThatThrownBy(() -> client.transactions(ACCOUNT, FROM, null))
                .isExactlyInstanceOf(expected)
                .hasMessageNotContaining(ACCOUNT);
    }

    @Test
    void stopsAfterMaximumPages() {
        api.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(okJson("""
                {"transactions": [], "continuation_key": "fake-endless-key"}
                """)));

        assertThatThrownBy(() -> client.transactions(ACCOUNT, FROM, null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(String.valueOf(EnableBankingClient.MAX_PAGES));
        api.verify(EnableBankingClient.MAX_PAGES, getRequestedFor(urlPathEqualTo(TRANSACTIONS)));
    }

    @Test
    void returnsEmptyListsForEmptyResponses() {
        api.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(aResponse().withStatus(200)));
        api.stubFor(get("/accounts/" + ACCOUNT + "/balances").willReturn(okJson("{}")));
        api.stubFor(get(urlPathEqualTo("/aspsps")).willReturn(okJson("{\"aspsps\": null}")));

        assertThat(client.transactions(ACCOUNT, FROM, null)).isEmpty();
        assertThat(client.balances(ACCOUNT)).isEmpty();
        assertThat(client.aspsps("FR")).isEmpty();
    }

    @Test
    void keepsUnreadableErrorBodyAsApiException() {
        api.stubFor(get(urlPathEqualTo(TRANSACTIONS))
                .willReturn(aResponse().withStatus(400).withBody("not json")));

        assertThatThrownBy(() -> client.transactions(ACCOUNT, FROM, null))
                .isInstanceOfSatisfying(EnableBankingApiException.class,
                        e -> assertThat(e.errorCode()).isNull());
    }

    @Test
    void startsAuthorizationWithSnakeCaseBody() {
        api.stubFor(post("/auth").willReturn(okJson("""
                {"url": "https://bank.example.test/consent", "authorization_id": "fake-authorization"}
                """)));

        var response = client.startAuthorization(new AuthRequest(
                new Access(OffsetDateTime.parse("2030-07-14T10:00:00Z")),
                new AspspReference("Fake Bank", "FR"),
                "fake-state",
                URI.create("https://localhost:8443/callback"),
                "personal"));

        assertThat(response.url()).isEqualTo(URI.create("https://bank.example.test/consent"));
        assertThat(response.authorizationId()).isEqualTo("fake-authorization");
        api.verify(postRequestedFor(urlPathEqualTo("/auth")).withRequestBody(equalToJson("""
                {"access": {"valid_until": "2030-07-14T10:00:00Z"},
                 "aspsp": {"name": "Fake Bank", "country": "FR"},
                 "state": "fake-state",
                 "redirect_url": "https://localhost:8443/callback",
                 "psu_type": "personal"}
                """)));
    }

    @Test
    void createsSessionWithAccounts() {
        api.stubFor(post("/sessions").withRequestBody(equalToJson("{\"code\": \"fake-code\"}"))
                .willReturn(okJson("""
                        {"session_id": "fake-session",
                         "access": {"valid_until": "2030-07-14T10:00:00Z"},
                         "accounts": [{"uid": "%s", "identification_hash": "fake-hash",
                                       "account_id": {"iban": "FR0000000000000000000000000"},
                                       "cash_account_type": "CACC", "currency": "EUR", "usage": "PRIV"}]}
                        """.formatted(ACCOUNT))));

        var session = client.createSession("fake-code");

        assertThat(session.sessionId()).isEqualTo("fake-session");
        assertThat(session.access().validUntil()).isEqualTo(OffsetDateTime.parse("2030-07-14T10:00:00Z"));
        assertThat(session.accounts()).singleElement().satisfies(account -> {
            assertThat(account.identificationHash()).isEqualTo("fake-hash");
            assertThat(account.accountId().iban()).isEqualTo("FR0000000000000000000000000");
            assertThat(account.cashAccountType()).isEqualTo("CACC");
        });
    }

    @Test
    void readsBalancesAspspsAndAccountDetails() {
        api.stubFor(get("/accounts/" + ACCOUNT + "/balances").willReturn(okJson("""
                {"balances": [{"name": "Fake", "balance_type": "XPCD",
                               "balance_amount": {"amount": "100.00", "currency": "EUR"}}]}
                """)));
        api.stubFor(get(urlPathEqualTo("/aspsps")).withQueryParam("country", equalTo("FR")).willReturn(okJson("""
                {"aspsps": [{"name": "Fake Bank", "country": "FR", "maximum_consent_validity": 15552000,
                             "psu_types": ["personal"], "beta": true}]}
                """)));
        api.stubFor(get("/accounts/" + ACCOUNT + "/details").willReturn(okJson("""
                {"uid": "%s", "identification_hash": "fake-hash", "currency": "EUR"}
                """.formatted(ACCOUNT))));

        assertThat(client.balances(ACCOUNT)).singleElement().satisfies(balance -> {
            assertThat(balance.balanceType()).isEqualTo("XPCD");
            assertThat(balance.balanceAmount().amount()).isEqualByComparingTo("100.00");
            assertThat(balance.referenceDate()).isNull();
        });
        assertThat(client.aspsps("FR")).singleElement().satisfies(aspsp -> {
            assertThat(aspsp.maximumConsentValidity()).isEqualTo(15552000L);
            assertThat(aspsp.beta()).isTrue();
        });
        assertThat(client.accountDetails(ACCOUNT).identificationHash()).isEqualTo("fake-hash");
    }

    private static void stubTransactionsError(int status, String error) {
        api.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(aResponse()
                .withStatus(status)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"message\": \"Fake error\", \"code\": %d, \"error\": \"%s\"}".formatted(status, error))));
    }

    private static String transaction(String entryReference, String status) {
        return """
                {"entry_reference": %s, "status": "%s", "credit_debit_indicator": "DBIT",
                 "transaction_amount": {"amount": "12.34", "currency": "EUR"},
                 "booking_date": "2030-01-10",
                 "remittance_information": ["ACHAT CB FAKE SHOP", "10.01.30 CARTE 0000"]}
                """.formatted(entryReference == null ? "null" : "\"" + entryReference + "\"", status);
    }
}
