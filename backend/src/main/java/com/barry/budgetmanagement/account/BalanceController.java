package com.barry.budgetmanagement.account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read access to the balances.
 */
@RestController
@RequestMapping("/api/balances")
class BalanceController {

    private final AccountRepository accounts;
    private final BalanceRepository balances;

    BalanceController(AccountRepository accounts, BalanceRepository balances) {
        this.accounts = accounts;
        this.balances = balances;
    }

    /**
     * @return the latest balance of each account that has one. The bank gives no date: it is timestamped with the
     * sync that read it.
     */
    @GetMapping
    List<BalanceView> latest() {
        return accounts.findAll().stream()
                .flatMap(account -> balances.findFirstByAccountOrderByObservedAtDesc(account).stream()
                        .map(balance -> BalanceView.of(account, balance)))
                .toList();
    }

    /**
     * @param observedAt time of the sync that read the balance
     */
    record BalanceView(UUID accountId, String accountName, String maskedIban, String balanceType, BigDecimal amount,
                       String currency, Instant observedAt) {

        static BalanceView of(Account account, Balance balance) {
            return new BalanceView(account.getId(), account.getDisplayName(), account.getMaskedIban(),
                    balance.getBalanceType(), balance.getAmount(), balance.getCurrency(), balance.getObservedAt());
        }
    }
}
