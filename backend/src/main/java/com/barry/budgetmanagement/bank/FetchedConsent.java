package com.barry.budgetmanagement.bank;

import java.time.Instant;
import java.util.List;
import lombok.NonNull;

/**
 * Consent completed at a data provider, in the bank-independent format.
 *
 * @param externalSessionId consent id at the provider (Enable Banking session id)
 * @param bankName          name of the bank as known by the provider
 * @param bankCountry       ISO 3166 country code of the bank
 * @param validUntil        end of the consent, to renew before
 * @param accounts          accounts covered by the consent
 */
public record FetchedConsent(
        @NonNull String externalSessionId,
        @NonNull String bankName,
        @NonNull String bankCountry,
        @NonNull Instant validUntil,
        @NonNull List<FetchedAccount> accounts) {

    public FetchedConsent {
        accounts = List.copyOf(accounts);
    }
}
