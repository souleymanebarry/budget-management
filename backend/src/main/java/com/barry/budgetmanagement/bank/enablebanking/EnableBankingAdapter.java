package com.barry.budgetmanagement.bank.enablebanking;

import com.barry.budgetmanagement.account.BankProvider;
import com.barry.budgetmanagement.bank.BankAdapter;
import com.barry.budgetmanagement.bank.FetchedAccount;
import com.barry.budgetmanagement.bank.FetchedBalance;
import com.barry.budgetmanagement.bank.FetchedTransaction;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.AccountResource;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.Amount;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.BalanceResource;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.RawTransaction;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.TransactionResource;
import com.barry.budgetmanagement.transaction.Direction;
import com.barry.budgetmanagement.transaction.TransactionStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import lombok.extern.log4j.Log4j2;

/**
 * {@link BankAdapter} for the La Banque Postale current account, read through Enable Banking.
 *
 * <p>Maps the API resources to the bank-independent format. What is specific to La Banque Postale (label,
 * operation type, statuses) is in {@link LaBanquePostaleFormat}. Accounts are keyed by
 * {@code identification_hash}, stable across consents; the {@code uid} is only used to call the API.
 *
 * <p>A resource that cannot be mapped (missing field, unknown status) is skipped with a warning that gives
 * the reason only, never bank data: one bad transaction must not block the sync of the others.
 */
@Log4j2
class EnableBankingAdapter implements BankAdapter {

    private final EnableBankingClient client;

    /**
     * Creates the adapter.
     *
     * @param client Enable Banking API client
     */
    EnableBankingAdapter(EnableBankingClient client) {
        this.client = client;
    }

    @Override
    public BankProvider provider() {
        return BankProvider.ENABLE_BANKING;
    }

    @Override
    public List<FetchedAccount> fetchAccounts(String externalSessionId) {
        List<FetchedAccount> accounts = new ArrayList<>();
        for (String uid : client.sessionAccounts(externalSessionId)) {
            toAccount(uid, client.accountDetails(uid)).ifPresent(accounts::add);
        }
        return accounts;
    }

    @Override
    public List<FetchedBalance> fetchBalances(String externalAccountId) {
        return client.balances(externalAccountId).stream()
                .flatMap(balance -> toBalance(balance).stream())
                .toList();
    }

    @Override
    public List<FetchedTransaction> fetchTransactions(String externalAccountId, LocalDate from, LocalDate to) {
        List<RawTransaction> received = client.transactions(externalAccountId, from, to);
        List<FetchedTransaction> transactions = received.stream()
                .flatMap(transaction -> toTransaction(transaction).stream())
                .toList();
        if (transactions.size() < received.size()) {
            log.warn("{} of {} transaction(s) skipped (see previous warnings)",
                    received.size() - transactions.size(), received.size());
        }
        return transactions;
    }

    // ---------------------------------------------------------------- accounts and balances

    /**
     * Maps an account; shared with the consent flow, whose session already holds the accounts.
     *
     * @param uid     account id within the current session, used if the resource has none
     * @param account account resource
     * @return the account, or empty without {@code identification_hash} or currency
     */
    static Optional<FetchedAccount> toAccount(String uid, AccountResource account) {
        if (account == null || isBlank(account.identificationHash())) {
            log.warn("Account skipped: no identification_hash, the only stable key");
            return Optional.empty();
        }
        if (isBlank(account.currency())) {
            log.warn("Account skipped: no currency");
            return Optional.empty();
        }
        return Optional.of(FetchedAccount.builder()
                .externalAccountKey(account.identificationHash())
                .externalAccountId(isBlank(account.uid()) ? uid : account.uid())
                .currency(account.currency())
                .displayName(isBlank(account.name()) ? account.product() : account.name())
                .maskedIban(account.accountId() == null ? null : maskIban(account.accountId().iban()))
                .build());
    }

    private static Optional<FetchedBalance> toBalance(BalanceResource balance) {
        Amount amount = balance.balanceAmount();
        if (isBlank(balance.balanceType()) || amount == null || amount.amount() == null || isBlank(amount.currency())) {
            log.warn("Balance skipped: type, amount or currency missing");
            return Optional.empty();
        }
        return Optional.of(new FetchedBalance(balance.balanceType(), amount.amount(), amount.currency()));
    }

    /**
     * Hides all but the first 4 and last 4 characters of an IBAN.
     *
     * @param iban IBAN, with or without spaces, or {@code null}
     * @return e.g. {@code FR76 **** 1234}, or {@code null} if there is no IBAN
     */
    static String maskIban(String iban) {
        if (isBlank(iban)) {
            return null;
        }
        String compact = iban.replaceAll("\\s", "");
        if (compact.length() <= 8) {
            return "****";
        }
        return compact.substring(0, 4) + " **** " + compact.substring(compact.length() - 4);
    }

    // ---------------------------------------------------------------- transactions

    private static Optional<FetchedTransaction> toTransaction(RawTransaction raw) {
        TransactionResource transaction = raw.data();
        Optional<TransactionStatus> status = LaBanquePostaleFormat.status(transaction.status());
        if (status.isEmpty()) {
            log.warn("Transaction skipped: unexpected status {}", transaction.status());
            return Optional.empty();
        }
        Amount amount = transaction.transactionAmount();
        if (amount == null || amount.amount() == null || isBlank(amount.currency())) {
            log.warn("Transaction skipped: amount or currency missing");
            return Optional.empty();
        }
        Direction direction = direction(transaction.creditDebitIndicator(), amount.amount());
        LocalDate date = Stream.of(transaction.bookingDate(), transaction.valueDate(), transaction.transactionDate())
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
        List<String> lines = transaction.remittanceInformation() == null ? List.of()
                : transaction.remittanceInformation().stream().filter(line -> !isBlank(line)).toList();
        if (date == null || lines.isEmpty()) {
            log.warn("Transaction skipped: no date or no label");
            return Optional.empty();
        }
        String label = LaBanquePostaleFormat.label(lines);
        try {
            return Optional.of(FetchedTransaction.builder()
                    .status(status.get())
                    .direction(direction)
                    .amount(amount.amount().abs())
                    .currency(amount.currency())
                    .bookingDate(date)
                    .rawLabelLines(lines)
                    .label(label)
                    .operationType(LaBanquePostaleFormat.operationType(label))
                    .entryReference(isBlank(transaction.entryReference()) ? null : transaction.entryReference())
                    .rawPayload(raw.json())
                    .build());
        } catch (IllegalArgumentException e) {
            // e.g. a booked transaction without entry reference: the message holds no bank data.
            log.warn("Transaction skipped: {}", e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Reads the direction from {@code credit_debit_indicator}, or from the sign of the amount without one.
     */
    private static Direction direction(String indicator, BigDecimal amount) {
        if ("CRDT".equals(indicator)) {
            return Direction.CREDIT;
        }
        if ("DBIT".equals(indicator)) {
            return Direction.DEBIT;
        }
        return amount.signum() < 0 ? Direction.DEBIT : Direction.CREDIT;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
