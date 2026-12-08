package com.barry.budgetmanagement.consent;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Anti-forgery {@code state} values of the consents in progress: random, single use, short-lived.
 *
 * <p>Kept in memory: the application runs as a single instance, and a consent interrupted by a restart
 * is simply started again.
 */
@Component
class ConsentStates {

    /**
     * Time left to the user to give the consent at the bank.
     */
    static final Duration LIFETIME = Duration.ofMinutes(15);

    private final Map<String, Instant> expiries = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final Clock clock;

    /**
     * Creates the store.
     *
     * @param clock clock giving the expiry of each state
     */
    ConsentStates(Clock clock) {
        this.clock = clock;
    }

    /**
     * Creates a new state, valid for {@link #LIFETIME}.
     *
     * @return the state, URL-safe
     */
    String create() {
        Instant now = clock.instant();
        expiries.values().removeIf(expiry -> !now.isBefore(expiry));
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        expiries.put(state, now.plus(LIFETIME));
        return state;
    }

    /**
     * Consumes a state: it can only be used once.
     *
     * @param state value received on the redirect URL, or {@code null}
     * @return {@code true} if it was issued here and has not expired
     */
    boolean consume(String state) {
        if (state == null) {
            return false;
        }
        Instant expiry = expiries.remove(state);
        return expiry != null && clock.instant().isBefore(expiry);
    }
}
