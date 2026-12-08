package com.barry.budgetmanagement.bank;

import com.barry.budgetmanagement.account.BankProvider;
import java.net.URI;

/**
 * Consent flow of one data provider: the user is sent to the bank, which redirects back with a code
 * exchanged for a consent. Each provider has its own implementation in its adapter package.
 */
public interface BankConsentProvider {

    /**
     * Returns the provider this flow belongs to.
     *
     * @return the provider
     */
    BankProvider provider();

    /**
     * Starts a consent, for the longest validity the bank accepts.
     *
     * @param state anti-forgery value, sent back unchanged on the redirect URL
     * @return the bank URL where the user authenticates and gives the consent
     * @throws BankAccessException   if the provider is rate limited or unavailable
     * @throws IllegalStateException if the configured bank cannot be found at the provider
     */
    URI startConsent(String state);

    /**
     * Exchanges the code received on the redirect URL for a consent.
     *
     * @param authorizationCode {@code code} parameter of the redirect URL
     * @return the consent and the accounts it covers
     * @throws BankAccessException   if the provider is rate limited or unavailable
     * @throws BankRejectedException if the provider refuses the code (expired or already used)
     */
    FetchedConsent completeConsent(String authorizationCode);
}
