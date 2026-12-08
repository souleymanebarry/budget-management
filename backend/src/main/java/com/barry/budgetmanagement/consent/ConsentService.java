package com.barry.budgetmanagement.consent;

import com.barry.budgetmanagement.account.Account;
import com.barry.budgetmanagement.account.AccountRepository;
import com.barry.budgetmanagement.account.BankConsent;
import com.barry.budgetmanagement.account.BankConsentRepository;
import com.barry.budgetmanagement.bank.BankConsentProvider;
import com.barry.budgetmanagement.bank.FetchedAccount;
import com.barry.budgetmanagement.bank.FetchedConsent;
import java.net.URI;
import java.time.Instant;
import lombok.extern.log4j.Log4j2;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consent flow: sends the user to the bank, then records the consent and attaches its accounts.
 *
 * <p>Accounts are found again by their stable key ({@code identification_hash}), so a renewal attaches
 * the existing account to the new consent instead of creating a second one. The previous consent is left
 * active: it stays valid at the bank until its own end, so renewing early never cuts the access.
 */
@Log4j2
@Service
class ConsentService {

    private final BankConsentProvider provider;
    private final ConsentStates states;
    private final BankConsentRepository consents;
    private final AccountRepository accounts;

    /**
     * Creates the service.
     *
     * @param provider consent flow of the data provider
     * @param states   anti-forgery states of the consents in progress
     * @param consents consent repository
     * @param accounts account repository
     */
    ConsentService(BankConsentProvider provider, ConsentStates states, BankConsentRepository consents,
                   AccountRepository accounts) {
        this.provider = provider;
        this.states = states;
        this.consents = consents;
        this.accounts = accounts;
    }

    /**
     * Starts a consent.
     *
     * @return the bank URL to send the user to
     */
    URI start() {
        return provider.startConsent(states.create());
    }

    /**
     * Completes a consent from the redirect of the bank.
     *
     * @param code  {@code code} parameter of the redirect
     * @param state {@code state} parameter of the redirect
     * @return the consent validity and the number of accounts attached
     * @throws InvalidConsentStateException if the state was not issued here, was already used or has expired;
     *                                      the provider is then not called
     */
    @Transactional
    ConsentResult complete(String code, String state) {
        if (!states.consume(state)) {
            throw new InvalidConsentStateException();
        }
        FetchedConsent fetched = provider.completeConsent(code);
        BankConsent consent = save(fetched);
        for (FetchedAccount fetchedAccount : fetched.accounts()) {
            attach(consent, fetchedAccount);
        }
        log.info("Consent recorded: {} account(s) attached, valid until {}",
                fetched.accounts().size(), fetched.validUntil());
        return new ConsentResult(fetched.validUntil(), fetched.accounts().size());
    }

    private BankConsent save(FetchedConsent fetched) {
        return consents.save(BankConsent.builder()
                .provider(provider.provider())
                .bankName(fetched.bankName())
                .bankCountry(fetched.bankCountry())
                .externalSessionId(fetched.externalSessionId())
                .validUntil(fetched.validUntil())
                .build());
    }

    private void attach(BankConsent consent, FetchedAccount fetched) {
        Account account = accounts
                .findByProviderAndExternalAccountKey(consent.getProvider(), fetched.externalAccountKey())
                .orElseGet(() -> Account.builder()
                        .provider(consent.getProvider())
                        .externalAccountKey(fetched.externalAccountKey())
                        .currency(fetched.currency())
                        .build());
        account.attachConsent(consent, fetched.externalAccountId());
        account.describe(fetched.displayName(), fetched.maskedIban());
        accounts.save(account);
    }

    /**
     * Outcome of a completed consent, without any bank data.
     *
     * @param validUntil end of the consent
     * @param accounts   number of accounts attached
     */
    record ConsentResult(Instant validUntil, int accounts) {
    }
}
