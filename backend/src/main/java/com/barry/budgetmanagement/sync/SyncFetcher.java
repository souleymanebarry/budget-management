package com.barry.budgetmanagement.sync;

import com.barry.budgetmanagement.account.Account;
import com.barry.budgetmanagement.account.BankProvider;
import com.barry.budgetmanagement.bank.BankAdapter;
import com.barry.budgetmanagement.bank.FetchedBalance;
import com.barry.budgetmanagement.bank.FetchedTransaction;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.stereotype.Component;

/**
 * Reads the transactions and the balances of an account at its bank, retrying transient errors.
 *
 * <p>Each call asks for a sliding window of {@value #WINDOW_DAYS} days, never from the last known date: booked
 * transactions show up the next day with a past booking date. No end date is sent, so that the bank also
 * returns the operations scheduled in the future.
 */
@Component
class SyncFetcher {

    /**
     * Days of the sliding window, before today.
     */
    static final int WINDOW_DAYS = 7;

    private static final ZoneId BANK_ZONE = ZoneId.of("Europe/Paris");

    private final Map<BankProvider, BankAdapter> adapters;
    private final RetryTemplate retry;
    private final Clock clock;

    /**
     * Creates the fetcher.
     *
     * @param adapters one adapter per data provider
     * @param retry    retries of the bank calls on transient errors
     * @param clock    clock of the window
     */
    SyncFetcher(List<BankAdapter> adapters, RetryTemplate retry, Clock clock) {
        this.adapters = adapters.stream().collect(Collectors.toUnmodifiableMap(BankAdapter::provider,
                Function.identity()));
        this.retry = retry;
        this.clock = clock;
    }

    /**
     * Reads the account at its bank.
     *
     * @param account account attached to an active consent
     * @return the transactions of the window and the current balances
     * @throws com.barry.budgetmanagement.bank.BankAccessException if the bank still fails after the retries
     */
    Fetched fetch(Account account) {
        BankAdapter adapter = adapters.get(account.getProvider());
        if (adapter == null) {
            throw new IllegalStateException("No bank adapter for " + account.getProvider());
        }
        String accountId = account.getExternalAccountId();
        LocalDate from = LocalDate.now(clock.withZone(BANK_ZONE)).minusDays(WINDOW_DAYS);
        List<FetchedTransaction> transactions = retry.invoke(() -> adapter.fetchTransactions(accountId, from, null));
        List<FetchedBalance> balances = retry.invoke(() -> adapter.fetchBalances(accountId));
        return new Fetched(transactions, balances);
    }

    /**
     * What the bank returned for one account.
     *
     * @param transactions transactions of the window, scheduled ones included
     * @param balances     current balances, without date
     */
    record Fetched(List<FetchedTransaction> transactions, List<FetchedBalance> balances) {
    }
}
