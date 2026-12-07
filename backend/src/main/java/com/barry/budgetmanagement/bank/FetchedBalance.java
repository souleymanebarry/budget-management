package com.barry.budgetmanagement.bank;

import java.math.BigDecimal;
import lombok.NonNull;

/**
 * Balance as returned by a bank adapter. Banks may give no date: the sync timestamps it.
 *
 * @param balanceType ISO 20022 balance type (XPCD, CLBD...)
 * @param amount      signed, negative when overdrawn
 * @param currency    ISO 4217 currency code
 */
public record FetchedBalance(@NonNull String balanceType, @NonNull BigDecimal amount, @NonNull String currency) {
}
