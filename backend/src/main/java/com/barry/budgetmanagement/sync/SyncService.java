package com.barry.budgetmanagement.sync;

import com.barry.budgetmanagement.account.Account;
import com.barry.budgetmanagement.account.AccountRepository;
import com.barry.budgetmanagement.account.Balance;
import com.barry.budgetmanagement.account.BalanceRepository;
import com.barry.budgetmanagement.bank.BankAccessException;
import com.barry.budgetmanagement.bank.BankConsentExpiredException;
import com.barry.budgetmanagement.bank.BankRateLimitedException;
import com.barry.budgetmanagement.bank.FetchedBalance;
import com.barry.budgetmanagement.bank.FetchedTransaction;
import com.barry.budgetmanagement.sync.SyncFetcher.Fetched;
import com.barry.budgetmanagement.transaction.BankTransaction;
import com.barry.budgetmanagement.transaction.BankTransactionRepository;
import com.barry.budgetmanagement.transaction.TransactionStatus;

import java.time.Clock;
import java.time.Instant;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import lombok.extern.log4j.Log4j2;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Synchronizes the transactions and the balance of each account, without duplicates.
 *
 * <ul>
 *   <li>The bank is read by {@link SyncFetcher}: sliding window, retries of transient errors.</li>
 *   <li>Booked transactions are deduplicated by their entry reference; pending and scheduled ones have none
 *       and are deleted, then reinserted from the latest answer.</li>
 *   <li>The bank is read before any database transaction. The data and the success of the sync are then
 *       written in one transaction: a failure leaves the stored data untouched, and the sync can be run
 *       again. The state of every sync is kept, failed ones included.</li>
 *   <li>Two syncs of the same account never run at the same time ({@link SyncLock}): the second one is
 *       skipped, not queued.</li>
 * </ul>
 */
@Log4j2
@Service
public class SyncService {

    private static final Set<TransactionStatus> REPLACED = EnumSet.of(TransactionStatus.PENDING,
            TransactionStatus.SCHEDULED);

    private final SyncFetcher fetcher;
    private final SyncLock lock;
    private final AccountRepository accounts;
    private final BankTransactionRepository transactions;
    private final BalanceRepository balances;
    private final SyncRunRepository runs;
    private final TransactionTemplate transaction;
    private final Clock clock;

    /**
     * Creates the service.
     *
     * @param fetcher      reader of the bank
     * @param lock         lock preventing two syncs of the same account at the same time
     * @param accounts     account repository
     * @param transactions transaction repository
     * @param balances     balance repository
     * @param runs         sync state repository
     * @param transaction  transaction boundaries, one per step
     * @param clock        clock of the timestamps
     */
    SyncService(SyncFetcher fetcher, SyncLock lock, AccountRepository accounts,
                BankTransactionRepository transactions, BalanceRepository balances, SyncRunRepository runs,
                TransactionTemplate transaction, Clock clock) {
        this.fetcher = fetcher;
        this.lock = lock;
        this.accounts = accounts;
        this.transactions = transactions;
        this.balances = balances;
        this.runs = runs;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * Synchronizes every account attached to an active consent, one after the other. A failed account does
     * not stop the others.
     *
     * @param trigger what started the sync
     * @return the state of each sync, and the accounts skipped because already being synchronized
     */
    public SyncOutcome syncAll(SyncTrigger trigger) {
        List<Account> syncable = accounts.findSyncable(clock.instant());
        if (syncable.isEmpty()) {
            log.warn("No account to sync: no active consent");
        }
        List<SyncRun> done = new ArrayList<>();
        int alreadyRunning = 0;
        for (Account account : syncable) {
            Optional<SyncRun> run = sync(account, trigger);
            if (run.isPresent()) {
                done.add(run.get());
            } else {
                alreadyRunning++;
            }
        }
        return new SyncOutcome(done, alreadyRunning);
    }

    /**
     * Synchronizes one account, unless a sync of it is already running. A bank failure is not thrown: it is
     * recorded in the returned state.
     *
     * @param account account attached to an active consent
     * @param trigger what started the sync
     * @return the state of the sync, or empty if a sync of the account was already running
     */
    public Optional<SyncRun> sync(Account account, SyncTrigger trigger) {
        Optional<SyncRun> run = lock.runIfFree(account.getId(), () -> syncLocked(account, trigger));
        if (run.isEmpty()) {
            log.info("Sync skipped: a sync of the account is already running");
        }
        return run;
    }

    private SyncRun syncLocked(Account account, SyncTrigger trigger) {
        UUID runId = transaction.execute(status -> runs.save(SyncRun.builder()
                .account(account).triggerType(trigger).startedAt(clock.instant()).build()).getId());
        try {
            Fetched fetched = fetcher.fetch(account);
            return transaction.execute(status -> store(runId, account.getId(), fetched));
        } catch (RuntimeException e) {
            return transaction.execute(status -> recordFailure(runId, e));
        }
    }

    private SyncRun store(UUID runId, UUID accountId, Fetched fetched) {
        Account account = accounts.findAndLockById(accountId).orElseThrow();
        SyncRun run = runs.findById(runId).orElseThrow();
        StoredCounts counts = replaceTransactions(account, run, fetched.transactions());
        saveBalances(account, run, fetched.balances());
        run.succeed(clock.instant(), fetched.transactions().size(), counts.inserted(), counts.replaced());
        log.info("Sync done: {} transaction(s) fetched, {} new booked, {} pending or scheduled, {} balance(s)",
                fetched.transactions().size(), counts.inserted(), counts.replaced(), fetched.balances().size());
        return runs.save(run);
    }

    /**
     * Deletes the pending and scheduled transactions of the account, inserts the booked ones not stored yet,
     * then reinserts the pending and scheduled ones of the latest answer.
     */
    private StoredCounts replaceTransactions(Account account, SyncRun run, List<FetchedTransaction> received) {
        transactions.deleteByAccountAndStatusIn(account, REPLACED);
        int inserted = 0;
        int replaced = 0;
        for (FetchedTransaction transaction : received) {
            BankTransaction stored = toTransaction(account, run, transaction);
            if (transaction.status() != TransactionStatus.BOOKED) {
                transactions.save(stored);
                replaced++;
            } else if (transactions.insertIfAbsent(stored)) {
                inserted++;
            }
        }
        return new StoredCounts(inserted, replaced);
    }

    /**
     * Saves the balances, timestamped with the sync time: the bank gives none.
     */
    private void saveBalances(Account account, SyncRun run, List<FetchedBalance> received) {
        Instant observedAt = clock.instant();
        for (FetchedBalance balance : received) {
            balances.save(Balance.builder()
                    .account(account)
                    .syncRun(run)
                    .balanceType(balance.balanceType())
                    .amount(balance.amount())
                    .currency(balance.currency())
                    .observedAt(observedAt)
                    .build());
        }
    }

    private static BankTransaction toTransaction(Account account, SyncRun run, FetchedTransaction received) {
        return BankTransaction.builder()
                .account(account)
                .syncRun(run)
                .status(received.status())
                .direction(received.direction())
                .amount(received.amount())
                .currency(received.currency())
                .bookingDate(received.bookingDate())
                .rawLabel(String.join("\n", received.rawLabelLines()))
                .label(received.label())
                .operationType(received.operationType())
                .entryReference(received.entryReference())
                .rawPayload(received.rawPayload())
                .build();
    }

    private SyncRun recordFailure(UUID runId, RuntimeException e) {
        SyncRun run = runs.findById(runId).orElseThrow();
        if (e instanceof BankConsentExpiredException) {
            run.getAccount().getConsent().markExpired();
        }
        SyncStatus status = e instanceof BankRateLimitedException ? SyncStatus.RATE_LIMITED : SyncStatus.FAILED;
        run.fail(status, clock.instant(), describe(e));
        if (e instanceof BankAccessException) {
            log.warn("Sync {}: {}", status, run.getErrorMessage());
        } else {
            log.error("Sync failed: {}", run.getErrorMessage());
        }
        return runs.save(run);
    }

    /**
     * Message kept with the sync and logged. Bank exceptions carry no bank data; others (database...) may
     * quote stored values, so only their type is kept.
     */
    private static String describe(RuntimeException e) {
        return e instanceof BankAccessException ? e.getMessage() : e.getClass().getName();
    }

    /**
     * Transactions written by a sync.
     *
     * @param inserted new booked transactions
     * @param replaced pending and scheduled transactions reinserted
     */
    private record StoredCounts(int inserted, int replaced) {
    }
}
