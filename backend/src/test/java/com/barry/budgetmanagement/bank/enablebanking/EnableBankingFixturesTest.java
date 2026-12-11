package com.barry.budgetmanagement.bank.enablebanking;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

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
 * The invented fixtures of the end-to-end scenario, read by the real adapter: they must keep the API format and
 * reproduce the pitfalls described in their README.
 */
class EnableBankingFixturesTest {

    @RegisterExtension
    static WireMockExtension api = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2030-03-18T06:00:00Z"), ZoneOffset.UTC);
    private static final String ACCOUNT = "fake-account-uid-1";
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
    void dayOneComesOnTwoPagesWithLegitimateDuplicatesPendingAndScheduled() {
        api.stubFor(get(urlPathEqualTo(TRANSACTIONS)).withQueryParam("continuation_key", absent())
                .willReturn(okJson(EnableBankingFixtures.json("day-1-transactions-page-1.json"))));
        api.stubFor(get(urlPathEqualTo(TRANSACTIONS))
                .withQueryParam("continuation_key", equalTo("fake-continuation-key-day-1"))
                .willReturn(okJson(EnableBankingFixtures.json("day-1-transactions-page-2.json"))));

        List<FetchedTransaction> transactions = fetch("2030-03-11");

        assertThat(transactions).extracting(FetchedTransaction::entryReference, FetchedTransaction::status)
                .containsExactly(
                        tuple("FKREF0000001", TransactionStatus.BOOKED),
                        tuple("FKREF0000002", TransactionStatus.BOOKED),
                        tuple("FKREF0000003", TransactionStatus.BOOKED),
                        tuple("FKREF0000004", TransactionStatus.BOOKED),
                        tuple("FKREF0000005", TransactionStatus.BOOKED),
                        tuple(null, TransactionStatus.PENDING),
                        tuple(null, TransactionStatus.SCHEDULED));
        // Legitimate duplicates: same content, different references.
        assertThat(transactions.get(1)).usingRecursiveComparison()
                .comparingOnlyFields("bookingDate", "amount", "direction", "label")
                .isEqualTo(transactions.get(2));
        assertThat(transactions.get(1).label()).isEqualTo("ACHAT CB FAKE BAKERY 12.03.30 CARTE NUMERO 000");
        assertThat(transactions.get(3).operationType()).isEqualTo("PRELEVEMENT DE");
        assertThat(transactions.get(4).direction()).isEqualTo(Direction.CREDIT);
        assertThat(transactions.get(6).bookingDate()).isEqualTo(LocalDate.parse("2030-03-25"));
    }

    @Test
    void dayTwoBooksThePendingOneAndALateOne() {
        api.stubFor(get(urlPathEqualTo(TRANSACTIONS))
                .willReturn(okJson(EnableBankingFixtures.json("day-2-transactions.json"))));

        List<FetchedTransaction> transactions = fetch("2030-03-12");

        assertThat(transactions).hasSize(9);
        assertThat(transactions).filteredOn(transaction -> "FKREF0000006".equals(transaction.entryReference()))
                .singleElement().satisfies(booked -> {
                    assertThat(booked.amount()).isEqualByComparingTo(new BigDecimal("27.80"));
                    assertThat(booked.label()).endsWith("FAKE MARKET CITY");
                });
        assertThat(transactions).filteredOn(transaction -> "FKREF0000007".equals(transaction.entryReference()))
                .singleElement().extracting(FetchedTransaction::bookingDate)
                .isEqualTo(LocalDate.parse("2030-03-17"));
        assertThat(transactions).filteredOn(transaction -> transaction.status() == TransactionStatus.PENDING)
                .singleElement().extracting(FetchedTransaction::amount)
                .isEqualTo(new BigDecimal("9.99"));
    }

    @Test
    void dayThreeNoLongerHasTheTransactionOutOfTheWindow() {
        api.stubFor(get(urlPathEqualTo(TRANSACTIONS))
                .willReturn(okJson(EnableBankingFixtures.json("day-3-transactions.json"))));

        assertThat(fetch("2030-03-13")).hasSize(8)
                .extracting(FetchedTransaction::entryReference).doesNotContain("FKREF0000001");
    }

    @Test
    void balancesHaveASingleExpectedBalance() {
        for (String day : List.of("day-1", "day-2", "day-3")) {
            api.stubFor(get("/accounts/" + ACCOUNT + "/balances")
                    .willReturn(okJson(EnableBankingFixtures.json(day + "-balances.json"))));

            assertThat(adapter.fetchBalances(ACCOUNT)).singleElement()
                    .satisfies(balance -> assertThat(balance.balanceType()).isEqualTo("XPCD"));
        }
    }

    private List<FetchedTransaction> fetch(String from) {
        return adapter.fetchTransactions(ACCOUNT, LocalDate.parse(from), null);
    }
}
