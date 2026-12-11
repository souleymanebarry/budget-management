package com.barry.budgetmanagement.scenario;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.barry.budgetmanagement.AbstractIntegrationTest;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingFixtures;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.SneakyThrows;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * End-to-end scenario: three successive syncs of the dataset account, from the invented Enable Banking responses
 * (enable-banking/fixtures, see its README) to the database, through the real adapter, sync and categorization.
 * Checks the pitfalls seen in the spike: legitimate duplicates, pending transactions booked under a new reference,
 * late bookings, scheduled operations, transactions leaving the sliding window.
 */
class SyncScenarioIT extends AbstractIntegrationTest {

    private static final String ACCOUNT_UID = "fake-account-uid-1";
    private static final String TRANSACTIONS = "/accounts/" + ACCOUNT_UID + "/transactions";
    private static final String BALANCES = "/accounts/" + ACCOUNT_UID + "/balances";
    private static final String RESTAURANTS = "0ca00000-0000-7000-8000-000000000002";

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    @SneakyThrows
    void threeSuccessiveSyncs() {
        dayOne();
        dayTwo();
        dayThree();
    }

    @SneakyThrows
    private void dayOne() {
        CLOCK.set(Instant.parse("2030-03-18T06:00:00Z"));
        BANK.stubFor(get(urlPathEqualTo(TRANSACTIONS)).withQueryParam("continuation_key", absent())
                .willReturn(okJson(EnableBankingFixtures.json("day-1-transactions-page-1.json"))));
        BANK.stubFor(get(urlPathEqualTo(TRANSACTIONS))
                .withQueryParam("continuation_key", equalTo("fake-continuation-key-day-1"))
                .willReturn(okJson(EnableBankingFixtures.json("day-1-transactions-page-2.json"))));
        BANK.stubFor(get(BALANCES).willReturn(okJson(EnableBankingFixtures.json("day-1-balances.json"))));

        sync(7, 5, 2);

        // Sliding window of 7 days, signed JWT on every call.
        BANK.verify(2, getRequestedFor(urlPathEqualTo(TRANSACTIONS)).withQueryParam("date_from", equalTo("2030-03-11"))
                .withHeader("Authorization", matching("Bearer [\\w-]+\\.[\\w-]+\\.[\\w-]+")));
        // Both legitimate duplicates are kept.
        assertThat(bookedReferences()).containsExactly("FKREF0000001", "FKREF0000002", "FKREF0000003",
                "FKREF0000004", "FKREF0000005");
        // The pending transaction of the dataset is replaced by the ones of the bank.
        assertThat(notBooked()).containsExactly(
                tuple("PENDING", new BigDecimal("27.80")), tuple("SCHEDULED", new BigDecimal("300.00")));
        assertThat(latestBalance()).containsEntry("amount", new BigDecimal("2345.67"))
                .containsEntry("observed_at", Instant.parse("2030-03-18T06:00:00Z"));
        // Categorized by the rules of the dataset, right after the sync.
        assertThat(category("FKREF0000001")).isEqualTo(tuple("Courses", "RULE"));
        assertThat(category("FKREF0000002")).isNull();
        assertThat(category("FKREF0000004")).isEqualTo(tuple("Logement", "RULE"));
        assertThat(category("FKREF0000005")).isEqualTo(tuple("Revenus", "RULE"));

        // Correction by hand of one of the duplicates.
        mvc.perform(put("/api/transactions/{id}/category", transactionId("FKREF0000002"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\": \"" + RESTAURANTS + "\"}"))
                .andExpect(status().isOk());
    }

    @SneakyThrows
    private void dayTwo() {
        CLOCK.set(Instant.parse("2030-03-19T06:00:00Z"));
        BANK.resetAll();
        BANK.stubFor(get(urlPathEqualTo(TRANSACTIONS))
                .willReturn(okJson(EnableBankingFixtures.json("day-2-transactions.json"))));
        BANK.stubFor(get(BALANCES).willReturn(okJson(EnableBankingFixtures.json("day-2-balances.json"))));

        sync(9, 2, 2);

        BANK.verify(getRequestedFor(urlPathEqualTo(TRANSACTIONS)).withQueryParam("date_from", equalTo("2030-03-12")));
        // The pending one booked under a new reference, and the late booking: added, no duplicate of day 1.
        assertThat(bookedReferences()).containsExactly("FKREF0000001", "FKREF0000002", "FKREF0000003",
                "FKREF0000004", "FKREF0000005", "FKREF0000006", "FKREF0000007");
        assertThat(notBooked()).containsExactly(
                tuple("PENDING", new BigDecimal("9.99")), tuple("SCHEDULED", new BigDecimal("300.00")));
        assertThat(latestBalance()).containsEntry("amount", new BigDecimal("2296.68"))
                .containsEntry("observed_at", Instant.parse("2030-03-19T06:00:00Z"));
        assertThat(category("FKREF0000006")).isEqualTo(tuple("Courses", "RULE"));
        assertThat(category("FKREF0000007")).isNull();
        // The manual correction survives the sync and the categorization that follows it.
        assertThat(category("FKREF0000002")).isEqualTo(tuple("Restaurants", "MANUAL"));
    }

    @SneakyThrows
    private void dayThree() {
        CLOCK.set(Instant.parse("2030-03-20T06:00:00Z"));
        BANK.resetAll();
        BANK.stubFor(get(urlPathEqualTo(TRANSACTIONS))
                .willReturn(okJson(EnableBankingFixtures.json("day-3-transactions.json"))));
        BANK.stubFor(get(BALANCES).willReturn(okJson(EnableBankingFixtures.json("day-3-balances.json"))));
        long rowsBefore = count("SELECT count(*) FROM bank_transaction");

        sync(8, 0, 2);

        BANK.verify(getRequestedFor(urlPathEqualTo(TRANSACTIONS)).withQueryParam("date_from", equalTo("2030-03-13")));
        // Nothing new; FKREF0000001, out of the window, stays in the database.
        assertThat(count("SELECT count(*) FROM bank_transaction")).isEqualTo(rowsBefore);
        assertThat(bookedReferences()).contains("FKREF0000001").hasSize(7);
        assertThat(category("FKREF0000002")).isEqualTo(tuple("Restaurants", "MANUAL"));
        assertThat(count("SELECT count(*) FROM balance WHERE observed_at >= '2030-03-18'")).isEqualTo(3);
    }

    /**
     * Runs the "refresh" of the API and checks the counts of its single sync.
     */
    @SneakyThrows
    private void sync(int fetched, int inserted, int pending) {
        mvc.perform(post("/api/sync"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.runs.length()").value(1))
                .andExpect(jsonPath("$.runs[0].status").value("SUCCESS"))
                .andExpect(jsonPath("$.runs[0].fetched").value(fetched))
                .andExpect(jsonPath("$.runs[0].inserted").value(inserted))
                .andExpect(jsonPath("$.runs[0].pending").value(pending));
    }

    private List<String> bookedReferences() {
        return jdbc.queryForList("SELECT entry_reference FROM bank_transaction WHERE status = 'BOOKED'"
                + " AND entry_reference LIKE 'FKREF%' ORDER BY entry_reference", String.class);
    }

    private List<Tuple> notBooked() {
        return jdbc.query("SELECT status, amount FROM bank_transaction WHERE status <> 'BOOKED' ORDER BY status",
                (row, i) -> tuple(row.getString("status"), row.getBigDecimal("amount")));
    }

    private Map<String, Object> latestBalance() {
        Map<String, Object> balance = jdbc.queryForMap(
                "SELECT amount, observed_at FROM balance ORDER BY observed_at DESC LIMIT 1");
        balance.put("observed_at", ((Timestamp) balance.get("observed_at")).toInstant());
        return balance;
    }

    private Tuple category(String reference) {
        List<Tuple> found = jdbc.query("""
                SELECT c.name, tc.origin FROM bank_transaction t
                JOIN transaction_category tc ON tc.transaction_id = t.id
                JOIN category c ON c.id = tc.category_id
                WHERE t.entry_reference = ?""",
                (row, i) -> tuple(row.getString("name"), row.getString("origin")), reference);
        return found.isEmpty() ? null : found.getFirst();
    }

    private String transactionId(String reference) {
        return jdbc.queryForObject("SELECT id FROM bank_transaction WHERE entry_reference = ?", String.class,
                reference);
    }

    private long count(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }
}
