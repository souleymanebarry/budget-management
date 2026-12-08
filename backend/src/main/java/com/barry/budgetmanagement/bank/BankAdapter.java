package com.barry.budgetmanagement.bank;

import com.barry.budgetmanagement.account.BankProvider;
import java.time.LocalDate;
import java.util.List;

/**
 * Access to the accounts of one data provider. Each provider has its own implementation in its own
 * sub-package (e.g. {@code bank.enablebanking}); nothing outside that sub-package depends on its types.
 *
 * <p>Implementations return the bank-independent format below and only throw
 * {@link BankAccessException} subtypes for expected failures.
 */
public interface BankAdapter {

    BankProvider provider();

    /**
     * Lists the accounts covered by a consent.
     *
     * @param externalSessionId consent id at the provider (Enable Banking session)
     * @return the accounts, empty if none
     * @throws BankAccessException if the provider is rate limited, the consent expired or the provider is unavailable
     */
    List<FetchedAccount> fetchAccounts(String externalSessionId);

    /**
     * Reads the current balances of an account.
     *
     * @param externalAccountId account id within the current consent
     * @return the balances, empty if none
     * @throws BankAccessException if the provider is rate limited, the consent expired or the provider is unavailable
     */
    List<FetchedBalance> fetchBalances(String externalAccountId);

    /**
     * Reads the transactions booked or pending between two dates, both included. Pagination is handled
     * by the adapter: the list is complete.
     *
     * @param externalAccountId account id within the current consent
     * @param from              start date, included
     * @param to                end date, included, or {@code null} for the bank's default, which also returns
     *                          the operations scheduled in the future
     * @return the transactions, empty if none
     * @throws BankAccessException if the provider is rate limited, the consent expired or the provider is unavailable
     */
    List<FetchedTransaction> fetchTransactions(String externalAccountId, LocalDate from, LocalDate to);
}
