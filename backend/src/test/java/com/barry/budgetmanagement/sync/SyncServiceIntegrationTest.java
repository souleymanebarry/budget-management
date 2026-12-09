package com.barry.budgetmanagement.sync;

import static org.assertj.core.api.Assertions.assertThat;

import com.barry.budgetmanagement.TestcontainersConfiguration;
import com.barry.budgetmanagement.account.Account;
import com.barry.budgetmanagement.account.AccountRepository;
import com.barry.budgetmanagement.account.Balance;
import com.barry.budgetmanagement.account.BalanceRepository;
import com.barry.budgetmanagement.account.BankConsent;
import com.barry.budgetmanagement.account.BankConsentRepository;
import com.barry.budgetmanagement.account.BankProvider;
import com.barry.budgetmanagement.account.ConsentStatus;
import com.barry.budgetmanagement.bank.BankAdapter;
import com.barry.budgetmanagement.bank.BankConsentExpiredException;
import com.barry.budgetmanagement.bank.BankRateLimitedException;
import com.barry.budgetmanagement.bank.BankUnavailableException;
import com.barry.budgetmanagement.bank.FetchedAccount;
import com.barry.budgetmanagement.bank.FetchedBalance;
import com.barry.budgetmanagement.bank.FetchedTransaction;
import com.barry.budgetmanagement.transaction.BankTransaction;
import com.barry.budgetmanagement.transaction.BankTransactionRepository;
import com.barry.budgetmanagement.transaction.Direction;
import com.barry.budgetmanagement.transaction.TransactionStatus;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sync against PostgreSQL, with a fake bank adapter. All data is invented.
 *
 * <p>Not transactional: the service opens its own transactions, whose commits and rollbacks are tested.
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({TestcontainersConfiguration.class, SyncConfiguration.class, SyncService.class, SyncFetcher.class,
        SyncLock.class, SyncServiceIntegrationTest.FakeBankConfiguration.class})
@ActiveProfiles("test")
class SyncServiceIntegrationTest {

    private static final Instant NOW = Instant.parse("2030-03-10T10:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2030-03-10");

    @Autowired
    SyncService service;
    @Autowired
    FakeBank bank;
    @Autowired
    BankConsentRepository consents;
    @Autowired
    AccountRepository accounts;
    @Autowired
    BankTransactionRepository transactions;
    @Autowired
    BalanceRepository balances;
    @Autowired
    SyncRunRepository runs;
    @Autowired
    DeliveredEvents events;

    private Account account;

    @BeforeEach
    void setUp() {
        balances.deleteAllInBatch();
        transactions.deleteAllInBatch();
        runs.deleteAllInBatch();
        accounts.deleteAllInBatch();
        consents.deleteAllInBatch();
        bank.reset();
        events.clear();
        account = accountWithConsent("fake-hash", Instant.parse("2030-07-01T00:00:00Z"));
    }

    @Test
    void firstSyncStoresTransactionsAndTimestampedBalance() {
        bank.transactions = List.of(
                booked("fake-ref-1", "12.50", TODAY.minusDays(2)),
                booked("fake-ref-2", "30.00", TODAY.minusDays(1)),
                pending("8.90"),
                scheduled("45.00", TODAY.plusDays(5)));

        SyncRun run = service.sync(account, SyncTrigger.MANUAL).orElseThrow();

        assertThat(run.getStatus()).isEqualTo(SyncStatus.SUCCESS);
        assertThat(run.getFetchedCount()).isEqualTo(4);
        assertThat(run.getInsertedCount()).isEqualTo(2);
        assertThat(run.getReplacedPendingCount()).isEqualTo(2);
        assertThat(run.getFinishedAt()).isEqualTo(NOW);
        assertThat(transactions.findAll()).hasSize(4);
        // Sliding window of 7 days, no end date so that scheduled operations come too.
        assertThat(bank.windows).containsExactly(new Window("fake-uid", TODAY.minusDays(7), null));
        assertThat(balances.findAll()).singleElement().satisfies(balance -> {
            assertThat(balance.getBalanceType()).isEqualTo("XPCD");
            assertThat(balance.getAmount()).isEqualByComparingTo("1234.56");
            assertThat(balance.getObservedAt()).isEqualTo(NOW);
        });
    }

    @Test
    void nextSyncAddsNoDuplicateAndReplacesPending() {
        bank.transactions = List.of(booked("fake-ref-1", "12.50", TODAY.minusDays(2)), pending("8.90"));
        service.sync(account, SyncTrigger.SCHEDULED).orElseThrow();
        // Next call: the pending one is now booked under a new reference and amount, a late booking appears
        // with a past date, and the first booked one has left the window.
        bank.transactions = List.of(
                booked("fake-ref-2", "9.10", TODAY.minusDays(1)),
                booked("fake-ref-3", "5.00", TODAY.minusDays(3)),
                pending("20.00"));

        SyncRun run = service.sync(account, SyncTrigger.SCHEDULED).orElseThrow();

        assertThat(run.getInsertedCount()).isEqualTo(2);
        assertThat(referencesOf(TransactionStatus.BOOKED))
                .containsExactlyInAnyOrder("fake-ref-1", "fake-ref-2", "fake-ref-3");
        assertThat(transactions.findByAccountAndStatusIn(account, List.of(TransactionStatus.PENDING)))
                .singleElement().satisfies(pending -> assertThat(pending.getAmount()).isEqualByComparingTo("20.00"));
    }

    @Test
    void replayedSyncChangesNothing() {
        bank.transactions = List.of(booked("fake-ref-1", "12.50", TODAY), pending("8.90"));
        service.sync(account, SyncTrigger.SCHEDULED).orElseThrow();

        SyncRun replay = service.sync(account, SyncTrigger.MANUAL).orElseThrow();

        assertThat(replay.getStatus()).isEqualTo(SyncStatus.SUCCESS);
        assertThat(replay.getInsertedCount()).isZero();
        assertThat(transactions.findAll()).hasSize(2);
    }

    @Test
    void bankFailureKeepsDataAndRecordsState() {
        bank.transactions = List.of(booked("fake-ref-1", "12.50", TODAY), pending("8.90"));
        service.sync(account, SyncTrigger.SCHEDULED).orElseThrow();
        bank.failure = new BankUnavailableException("fake outage", null);

        SyncRun run = service.sync(account, SyncTrigger.SCHEDULED).orElseThrow();

        assertThat(run.getStatus()).isEqualTo(SyncStatus.FAILED);
        assertThat(run.getErrorMessage()).isEqualTo("fake outage");
        assertThat(run.getFinishedAt()).isEqualTo(NOW);
        assertThat(transactions.findAll()).hasSize(2);
        assertThat(runs.findById(run.getId())).get()
                .satisfies(stored -> assertThat(stored.getStatus()).isEqualTo(SyncStatus.FAILED));
    }

    @Test
    void storageFailureRollsBackWholeSyncAndKeepsNoValue() {
        bank.transactions = List.of(booked("fake-ref-1", "12.50", TODAY), pending("8.90"));
        service.sync(account, SyncTrigger.SCHEDULED).orElseThrow();
        // Too long for the currency column: the database refuses it after the pending ones were deleted.
        bank.transactions = List.of(pending("3.00"), booked("fake-ref-2", "7.00", TODAY, "EUROS"));

        SyncRun run = service.sync(account, SyncTrigger.SCHEDULED).orElseThrow();

        assertThat(run.getStatus()).isEqualTo(SyncStatus.FAILED);
        assertThat(run.getErrorMessage()).doesNotContain("fake-ref", "EUROS");
        assertThat(referencesOf(TransactionStatus.BOOKED)).containsExactly("fake-ref-1");
        assertThat(transactions.findByAccountAndStatusIn(account, List.of(TransactionStatus.PENDING)))
                .singleElement().satisfies(pending -> assertThat(pending.getAmount()).isEqualByComparingTo("8.90"));
        assertThat(balances.count()).isEqualTo(1);
    }

    @Test
    void rateLimitIsNotAFailure() {
        bank.failure = new BankRateLimitedException("fake rate limit", null);

        SyncRun run = service.sync(account, SyncTrigger.SCHEDULED).orElseThrow();

        assertThat(run.getStatus()).isEqualTo(SyncStatus.RATE_LIMITED);
        // Not retried: the next scheduled sync will try again.
        assertThat(bank.windows).hasSize(1);
        assertThat(consents.findAll()).singleElement()
                .satisfies(consent -> assertThat(consent.getStatus()).isEqualTo(ConsentStatus.ACTIVE));
    }

    @Test
    void expiredConsentIsMarkedAndNoLongerSynced() {
        bank.failure = new BankConsentExpiredException("fake expiry", null);

        SyncRun run = service.sync(account, SyncTrigger.SCHEDULED).orElseThrow();

        assertThat(run.getStatus()).isEqualTo(SyncStatus.FAILED);
        assertThat(consents.findAll()).singleElement()
                .satisfies(consent -> assertThat(consent.getStatus()).isEqualTo(ConsentStatus.EXPIRED));
        assertThat(service.syncAll(SyncTrigger.SCHEDULED).runs()).isEmpty();
    }

    @Test
    void syncAllSkipsEndedConsentsAndGoesOnAfterAFailure() {
        accountWithConsent("fake-hash-ended", NOW.minusSeconds(1));
        Account second = accountWithConsent("fake-hash-2", Instant.parse("2030-07-01T00:00:00Z"));
        bank.failingAccount = account.getExternalAccountId();
        bank.transactions = List.of(booked("fake-ref-1", "12.50", TODAY));

        List<SyncRun> result = service.syncAll(SyncTrigger.SCHEDULED).runs();

        assertThat(result).extracting(SyncRun::getStatus).containsExactly(SyncStatus.FAILED, SyncStatus.SUCCESS);
        assertThat(transactions.findByAccountAndStatusIn(second, List.of(TransactionStatus.BOOKED))).hasSize(1);
    }

    @Test
    void retriesTransientFailureThenSucceeds() {
        bank.transactions = List.of(booked("fake-ref-1", "12.50", TODAY));
        bank.transientFailures = 2;

        SyncRun run = service.sync(account, SyncTrigger.SCHEDULED).orElseThrow();

        assertThat(run.getStatus()).isEqualTo(SyncStatus.SUCCESS);
        assertThat(bank.windows).hasSize(3);
        assertThat(transactions.count()).isEqualTo(1);
    }

    @Test
    void givesUpAfterRetries() {
        bank.failure = new BankUnavailableException("fake outage", null);

        SyncRun run = service.sync(account, SyncTrigger.SCHEDULED).orElseThrow();

        assertThat(run.getStatus()).isEqualTo(SyncStatus.FAILED);
        // First attempt and the two retries of application-test.yaml.
        assertThat(bank.windows).hasSize(3);
    }

    @Test
    void skipsAccountAlreadyBeingSynchronizedThenReleasesIt() {
        List<Optional<SyncRun>> concurrent = new ArrayList<>();
        // While the first sync holds the lock, a second one starts (e.g. the refresh button).
        bank.duringFetch = () -> concurrent.add(service.sync(account, SyncTrigger.MANUAL));

        SyncRun run = service.sync(account, SyncTrigger.SCHEDULED).orElseThrow();

        assertThat(run.getStatus()).isEqualTo(SyncStatus.SUCCESS);
        assertThat(concurrent).containsExactly(Optional.empty());
        assertThat(runs.count()).isEqualTo(1);
        bank.duringFetch = null;
        assertThat(service.sync(account, SyncTrigger.MANUAL)).isPresent();
    }

    @Test
    void syncAllReportsAccountsAlreadyBeingSynchronized() {
        List<SyncOutcome> concurrent = new ArrayList<>();
        bank.duringFetch = () -> concurrent.add(service.syncAll(SyncTrigger.MANUAL));

        service.sync(account, SyncTrigger.SCHEDULED).orElseThrow();

        assertThat(concurrent).singleElement().satisfies(outcome -> {
            assertThat(outcome.runs()).isEmpty();
            assertThat(outcome.alreadyRunning()).isEqualTo(1);
            assertThat(outcome.onlyAlreadyRunning()).isTrue();
        });
    }

    @Test
    void successfulSyncAnnouncesItsTransactionsAfterCommit() {
        bank.transactions = List.of(booked("fake-ref-1", "12.50", TODAY), pending("8.90"));

        SyncRun run = service.sync(account, SyncTrigger.SCHEDULED).orElseThrow();

        assertThat(events.received).containsExactly(new TransactionsSynchronized(account.getId(), run.getId()));
        // Delivered after commit: the consumer already sees the stored transactions.
        assertThat(events.transactionsSeen).containsExactly(2L);
    }

    @Test
    void failedSyncAnnouncesNothing() {
        bank.failure = new BankUnavailableException("fake outage", null);
        service.sync(account, SyncTrigger.SCHEDULED).orElseThrow();
        bank.failure = null;
        // Refused by the database after the pending ones were deleted: the write is rolled back.
        bank.transactions = List.of(pending("3.00"), booked("fake-ref-2", "7.00", TODAY, "EUROS"));
        service.sync(account, SyncTrigger.SCHEDULED).orElseThrow();

        assertThat(events.received).isEmpty();
    }

    @Test
    void skippedSyncAnnouncesNothing() {
        bank.duringFetch = () -> service.sync(account, SyncTrigger.MANUAL);

        service.sync(account, SyncTrigger.SCHEDULED).orElseThrow();

        assertThat(events.received).hasSize(1);
    }

    private Account accountWithConsent(String key, Instant validUntil) {
        BankConsent consent = consents.save(BankConsent.builder().provider(BankProvider.ENABLE_BANKING)
                .bankName("Fake Postal Bank").bankCountry("FR").externalSessionId("fake-session-" + key)
                .validUntil(validUntil).build());
        Account created = Account.builder().provider(BankProvider.ENABLE_BANKING).externalAccountKey(key)
                .currency("EUR").build();
        created.attachConsent(consent, key.equals("fake-hash") ? "fake-uid" : "fake-uid-" + key);
        return accounts.save(created);
    }

    private List<String> referencesOf(TransactionStatus status) {
        return transactions.findByAccountAndStatusIn(account, List.of(status)).stream()
                .map(BankTransaction::getEntryReference).toList();
    }

    private static FetchedTransaction booked(String reference, String amount, LocalDate date) {
        return booked(reference, amount, date, "EUR");
    }

    private static FetchedTransaction booked(String reference, String amount, LocalDate date, String currency) {
        return transaction(TransactionStatus.BOOKED, amount, date, currency).entryReference(reference).build();
    }

    private static FetchedTransaction pending(String amount) {
        return transaction(TransactionStatus.PENDING, amount, TODAY, "EUR").build();
    }

    private static FetchedTransaction scheduled(String amount, LocalDate date) {
        return transaction(TransactionStatus.SCHEDULED, amount, date, "EUR").build();
    }

    private static FetchedTransaction.FetchedTransactionBuilder transaction(TransactionStatus status, String amount,
                                                                            LocalDate date, String currency) {
        return FetchedTransaction.builder()
                .status(status)
                .direction(Direction.DEBIT)
                .amount(new BigDecimal(amount))
                .currency(currency)
                .bookingDate(date)
                .rawLabelLines(List.of("ACHAT CB FAKE SHOP", "CARTE 0000"))
                .label("ACHAT CB FAKE SHOP CARTE 0000")
                .operationType("ACHAT CB")
                .rawPayload("{\"fake\": true}");
    }

    record Window(String accountId, LocalDate from, LocalDate to) {
    }

    /**
     * Returns the configured transactions and one XPCD balance, or throws the configured failure.
     */
    static class FakeBank implements BankAdapter {
        List<FetchedTransaction> transactions = List.of();
        RuntimeException failure;
        String failingAccount;
        int transientFailures;
        Runnable duringFetch;
        final List<Window> windows = new ArrayList<>();

        void reset() {
            transactions = List.of();
            failure = null;
            failingAccount = null;
            transientFailures = 0;
            duringFetch = null;
            windows.clear();
        }

        @Override
        public BankProvider provider() {
            return BankProvider.ENABLE_BANKING;
        }

        @Override
        public List<FetchedAccount> fetchAccounts(String externalSessionId) {
            return List.of();
        }

        @Override
        public List<FetchedBalance> fetchBalances(String externalAccountId) {
            return List.of(new FetchedBalance("XPCD", new BigDecimal("1234.56"), "EUR"));
        }

        @Override
        public List<FetchedTransaction> fetchTransactions(String externalAccountId, LocalDate from, LocalDate to) {
            windows.add(new Window(externalAccountId, from, to));
            if (duringFetch != null) {
                Runnable task = duringFetch;
                duringFetch = null;
                task.run();
            }
            if (transientFailures > 0) {
                transientFailures--;
                throw new BankUnavailableException("fake transient outage", null);
            }
            if (failure != null) {
                throw failure;
            }
            if (externalAccountId.equals(failingAccount)) {
                throw new BankUnavailableException("fake outage", null);
            }
            return transactions;
        }
    }

    /**
     * Consumer of the sync event, listening like the real ones: after commit.
     */
    static class DeliveredEvents {
        final List<TransactionsSynchronized> received = new ArrayList<>();
        final List<Long> transactionsSeen = new ArrayList<>();
        private final BankTransactionRepository transactions;

        DeliveredEvents(BankTransactionRepository transactions) {
            this.transactions = transactions;
        }

        void clear() {
            received.clear();
            transactionsSeen.clear();
        }

        @TransactionalEventListener
        void on(TransactionsSynchronized event) {
            received.add(event);
            transactionsSeen.add(transactions.count());
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeBankConfiguration {
        @Bean
        DeliveredEvents deliveredEvents(BankTransactionRepository transactions) {
            return new DeliveredEvents(transactions);
        }

        @Bean
        FakeBank fakeBank() {
            return new FakeBank();
        }

        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}
