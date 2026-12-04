package com.barry.budgetmanagement.bank;

import lombok.Builder;
import lombok.NonNull;

/**
 * Account as returned by a bank adapter.
 *
 * @param externalAccountKey stable across consents (Enable Banking identification_hash): the key
 * @param externalAccountId  only valid for the current consent (Enable Banking uid): never a key
 * @param maskedIban         IBAN with most digits hidden, or null
 */
@Builder
public record FetchedAccount(
        @NonNull String externalAccountKey,
        @NonNull String externalAccountId,
        @NonNull String currency,
        String displayName,
        String maskedIban) {
}
