package com.barry.budgetmanagement.bank.enablebanking;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.barry.budgetmanagement.account.BankProvider;
import com.barry.budgetmanagement.bank.FetchedTransaction;
import com.barry.budgetmanagement.transaction.Direction;
import com.barry.budgetmanagement.transaction.TransactionStatus;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * All responses are invented: no real account, amount, label or identifier.
 */
class EnableBankingAdapterTest {

    @RegisterExtension
    static WireMockExtension api = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2030-01-15T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate FROM = LocalDate.of(2030, 1, 8);
    private static final LocalDate TO = LocalDate.of(2030, 1, 15);
    private static final String ACCOUNT = "00000000-0000-0000-0000-00000000000a";
    private static final String OTHER_ACCOUNT = "00000000-0000-0000-0000-00000000000b";
    private static final String TRANSACTIONS = "/accounts/" + ACCOUNT + "/transactions";

    private EnableBankingAdapter adapter;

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
        adapter = new EnableBankingAdapter(new EnableBankingClient(properties, jwtFactory, CLOCK));
    }

    @Test
    void isTheEnableBankingProvider() {
        assertThat(adapter.provider()).isEqualTo(BankProvider.ENABLE_BANKING);
    }

    // ---------------------------------------------------------------- accounts

    @Test
    void keysAccountsByIdentificationHash() {
        api.stubFor(get("/sessions/fake-session").willReturn(okJson("""
                {"accounts": ["%s", "%s"], "status": "AUTHORIZED"}
                """.formatted(ACCOUNT, OTHER_ACCOUNT))));
        api.stubFor(get("/accounts/" + ACCOUNT + "/details").willReturn(okJson("""
                {"uid": "%s", "identification_hash": "fake-hash", "currency": "EUR",
                 "account_id": {"iban": "FR76 0000 0000 0000 0000 0001 234"},
                 "cash_account_type": "CACC", "product": "Fake current account"}
                """.formatted(ACCOUNT))));
        // No identification_hash: it could not be found again after a new consent.
        api.stubFor(get("/accounts/" + OTHER_ACCOUNT + "/details").willReturn(okJson("""
                {"uid": "%s", "currency": "EUR"}
                """.formatted(OTHER_ACCOUNT))));

        assertThat(adapter.fetchAccounts("fake-session")).singleElement().satisfies(account -> {
            assertThat(account.externalAccountKey()).isEqualTo("fake-hash");
            assertThat(account.externalAccountId()).isEqualTo(ACCOUNT);
            assertThat(account.currency()).isEqualTo("EUR");
            assertThat(account.displayName()).isEqualTo("Fake current account");
            assertThat(account.maskedIban()).isEqualTo("FR76 **** 1234");
        });
    }

    @Test
    void masksIban() {
        assertThat(EnableBankingAdapter.maskIban("FR7600000000000000000001234")).isEqualTo("FR76 **** 1234");
        assertThat(EnableBankingAdapter.maskIban("FR76123")).isEqualTo("****");
        assertThat(EnableBankingAdapter.maskIban(" ")).isNull();
        assertThat(EnableBankingAdapter.maskIban(null)).isNull();
    }

    // ---------------------------------------------------------------- balances

    @Test
    void mapsBalancesAndSkipsIncompleteOnes() {
        api.stubFor(get("/accounts/" + ACCOUNT + "/balances").willReturn(okJson("""
                {"balances": [
                  {"balance_type": "XPCD", "balance_amount": {"amount": "-12.50", "currency": "EUR"}},
                  {"balance_type": "CLBD"}
                ]}
                """)));

        assertThat(adapter.fetchBalances(ACCOUNT)).singleElement().satisfies(balance -> {
            assertThat(balance.balanceType()).isEqualTo("XPCD");
            assertThat(balance.amount()).isEqualByComparingTo("-12.50");
            assertThat(balance.currency()).isEqualTo("EUR");
        });
    }

    // ---------------------------------------------------------------- transactions

    @Test
    void mapsBookedTransaction() {
        stubTransactions(transaction("\"REF-1\"", "BOOK", "DBIT", "12.34",
                "\"ACHAT CB FAKE SHOP\", \"10.01.30 CARTE 0000\""));

        FetchedTransaction transaction = adapter.fetchTransactions(ACCOUNT, FROM, TO).getFirst();

        assertThat(transaction.status()).isEqualTo(TransactionStatus.BOOKED);
        assertThat(transaction.direction()).isEqualTo(Direction.DEBIT);
        assertThat(transaction.amount()).isEqualByComparingTo(new BigDecimal("12.34"));
        assertThat(transaction.currency()).isEqualTo("EUR");
        assertThat(transaction.bookingDate()).isEqualTo(LocalDate.of(2030, 1, 10));
        assertThat(transaction.rawLabelLines()).containsExactly("ACHAT CB FAKE SHOP", "10.01.30 CARTE 0000");
        assertThat(transaction.label()).isEqualTo("ACHAT CB FAKE SHOP 10.01.30 CARTE 0000");
        assertThat(transaction.operationType()).isEqualTo("ACHAT CB");
        assertThat(transaction.entryReference()).isEqualTo("REF-1");
        assertThat(transaction.rawPayload()).contains("\"entry_reference\":\"REF-1\"");
    }

    @Test
    void mapsPendingAndScheduledTransactionsWithoutReference() {
        stubTransactions(
                transaction("null", "PDNG", "CRDT", "100.00", "\"VIREMENT DE FAKE EMPLOYER\""),
                transaction("null", "OTHR", "DBIT", "30.00", "\"PRELEVEMENT DE FAKE ENERGY\""));

        List<FetchedTransaction> transactions = adapter.fetchTransactions(ACCOUNT, FROM, TO);

        assertThat(transactions).extracting(FetchedTransaction::status, FetchedTransaction::direction,
                        FetchedTransaction::operationType, FetchedTransaction::entryReference)
                .containsExactly(
                        tuple(TransactionStatus.PENDING, Direction.CREDIT,
                                "VIREMENT DE", null),
                        tuple(TransactionStatus.SCHEDULED, Direction.DEBIT,
                                "PRELEVEMENT DE", null));
    }

    @Test
    void usesSignOfAmountWithoutIndicator() {
        stubTransactions(transaction("\"REF-1\"", "BOOK", null, "-5.00", "\"FRAIS FAKE\""));

        FetchedTransaction transaction = adapter.fetchTransactions(ACCOUNT, FROM, TO).getFirst();

        assertThat(transaction.direction()).isEqualTo(Direction.DEBIT);
        assertThat(transaction.amount()).isEqualByComparingTo("5.00");
    }

    @Test
    void skipsTransactionsThatCannotBeMapped() {
        stubTransactions(
                transaction("\"REF-1\"", "BOOK", "DBIT", "1.00", "\"ACHAT CB FAKE SHOP\""),
                transaction("\"REF-2\"", "CNCL", "DBIT", "2.00", "\"ACHAT CB FAKE SHOP\""),
                transaction("null", "BOOK", "DBIT", "3.00", "\"ACHAT CB FAKE SHOP\""),
                transaction("\"REF-4\"", "BOOK", "DBIT", "4.00", ""),
                """
                {"entry_reference": "REF-5", "status": "BOOK", "credit_debit_indicator": "DBIT",
                 "booking_date": "2030-01-10", "remittance_information": ["ACHAT CB FAKE SHOP"]}
                """);

        assertThat(adapter.fetchTransactions(ACCOUNT, FROM, TO))
                .extracting(FetchedTransaction::entryReference)
                .containsExactly("REF-1");
    }

    private static void stubTransactions(String... transactions) {
        api.stubFor(get(urlPathEqualTo(TRANSACTIONS)).willReturn(okJson(
                "{\"transactions\": [" + String.join(", ", transactions) + "]}")));
    }

    private static String transaction(String entryReference, String status, String indicator, String amount,
                                      String labelLines) {
        return """
                {"entry_reference": %s, "status": "%s", "credit_debit_indicator": %s,
                 "transaction_amount": {"amount": "%s", "currency": "EUR"},
                 "booking_date": "2030-01-10",
                 "remittance_information": [%s]}
                """.formatted(entryReference, status, indicator == null ? "null" : "\"" + indicator + "\"",
                amount, labelLines);
    }
}
