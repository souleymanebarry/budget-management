package com.barry.budgetmanagement.bank.enablebanking;

import com.barry.budgetmanagement.account.BankProvider;
import com.barry.budgetmanagement.bank.BankConsentProvider;
import com.barry.budgetmanagement.bank.BankRejectedException;
import com.barry.budgetmanagement.bank.FetchedAccount;
import com.barry.budgetmanagement.bank.FetchedConsent;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.Access;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.Aspsp;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.AspspReference;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.AuthRequest;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.SessionResponse;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import lombok.extern.log4j.Log4j2;

/**
 * Consent flow through Enable Banking: {@code POST /auth} sends the user to the bank, {@code POST /sessions}
 * turns the code of the redirect into a session.
 *
 * <p>The bank is looked up in {@code GET /aspsps} by name (or a fragment of it), so that its exact name and
 * maximum consent validity come from the API rather than from the configuration.
 */
@Log4j2
class EnableBankingConsentProvider implements BankConsentProvider {

    /**
     * Requested validity when the bank does not announce one: the DSP2 maximum.
     */
    static final Duration DEFAULT_VALIDITY = Duration.ofDays(180);

    /**
     * Kept below the bank maximum, so that the request is never refused for exceeding it.
     */
    static final Duration VALIDITY_MARGIN = Duration.ofMinutes(1);

    private final EnableBankingClient client;
    private final EnableBankingProperties properties;
    private final EnableBankingAspspProperties aspsp;
    private final Clock clock;

    /**
     * Creates the consent flow.
     *
     * @param client     API client
     * @param properties redirect URL
     * @param aspsp      bank to ask the consent for
     * @param clock      clock giving the start of the consent
     */
    EnableBankingConsentProvider(EnableBankingClient client, EnableBankingProperties properties,
                                 EnableBankingAspspProperties aspsp, Clock clock) {
        this.client = client;
        this.properties = properties;
        this.aspsp = aspsp;
        this.clock = clock;
    }

    @Override
    public BankProvider provider() {
        return BankProvider.ENABLE_BANKING;
    }

    @Override
    public URI startConsent(String state) {
        Aspsp bank = findBank();
        OffsetDateTime validUntil = consentEnd(bank);
        log.info("Starting a consent at {} until {}", bank.name(), validUntil);
        return client.startAuthorization(new AuthRequest(
                new Access(validUntil),
                new AspspReference(bank.name(), bank.country()),
                state,
                properties.redirectUrl(),
                aspsp.psuType())).url();
    }

    /**
     * Ends the consent at the longest validity the bank accepts, minus a margin, to the second.
     */
    private OffsetDateTime consentEnd(Aspsp bank) {
        Duration validity = bank.maximumConsentValidity() == null
                ? DEFAULT_VALIDITY : Duration.ofSeconds(bank.maximumConsentValidity());
        return OffsetDateTime.now(clock.withZone(ZoneOffset.UTC))
                .plus(validity.minus(VALIDITY_MARGIN))
                .truncatedTo(ChronoUnit.SECONDS);
    }

    @Override
    public FetchedConsent completeConsent(String authorizationCode) {
        SessionResponse session = createSession(authorizationCode);
        List<FetchedAccount> accounts = accountsOf(session);
        AspspReference bank = bankOf(session);
        log.info("Consent completed: {} account(s) until {}", accounts.size(), session.access().validUntil());
        return new FetchedConsent(session.sessionId(), bank.name(), bank.country(),
                session.access().validUntil().toInstant(), accounts);
    }

    /**
     * Exchanges the code for a session that has an id and a validity.
     */
    private SessionResponse createSession(String authorizationCode) {
        SessionResponse session;
        try {
            session = client.createSession(authorizationCode);
        } catch (EnableBankingApiException e) {
            // Neither a rate limit nor an outage: the code itself is refused.
            throw new BankRejectedException(e.getMessage(), e);
        }
        if (session == null || session.sessionId() == null || session.access() == null
                || session.access().validUntil() == null) {
            throw new IllegalStateException("Enable Banking session without id or validity");
        }
        return session;
    }

    /**
     * Converts the accounts of the session, skipping those without a stable key.
     */
    private static List<FetchedAccount> accountsOf(SessionResponse session) {
        if (session.accounts() == null) {
            return List.of();
        }
        return session.accounts().stream()
                .flatMap(account -> EnableBankingAdapter.toAccount(account.uid(), account).stream())
                .toList();
    }

    /**
     * Returns the bank named in the session, or the configured one if the session has none.
     */
    private AspspReference bankOf(SessionResponse session) {
        return Optional.ofNullable(session.aspsp())
                .filter(reference -> reference.name() != null && reference.country() != null)
                .orElseGet(() -> new AspspReference(aspsp.name(), aspsp.country()));
    }

    /**
     * Finds the configured bank: an exact name wins, otherwise the fragment must match a single bank.
     */
    private Aspsp findBank() {
        String wanted = aspsp.name().toLowerCase(Locale.ROOT);
        List<Aspsp> banks = client.aspsps(aspsp.country()).stream()
                .filter(bank -> bank.name() != null && bank.name().toLowerCase(Locale.ROOT).contains(wanted))
                .toList();
        Optional<Aspsp> exact = banks.stream().filter(bank -> bank.name().equalsIgnoreCase(aspsp.name())).findFirst();
        if (exact.isPresent()) {
            return exact.get();
        }
        if (banks.size() != 1) {
            throw new IllegalStateException(banks.size() + " bank(s) of " + aspsp.country() + " match \""
                    + aspsp.name() + "\": set enable-banking.aspsp.name to the exact name");
        }
        return banks.getFirst();
    }
}
