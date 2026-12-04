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

    /** Accounts covered by a consent (Enable Banking session). */
    List<FetchedAccount> fetchAccounts(String externalSessionId);

    /** Current balances of an account, identified by its id within the current consent. */
    List<FetchedBalance> fetchBalances(String externalAccountId);

    /**
     * Transactions booked or pending between two dates, both included. Pagination is handled by the
     * adapter: the list is complete.
     */
    List<FetchedTransaction> fetchTransactions(String externalAccountId, LocalDate from, LocalDate to);
}
