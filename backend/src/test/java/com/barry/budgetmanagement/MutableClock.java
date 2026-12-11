package com.barry.budgetmanagement;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import lombok.NonNull;

/**
 * Test clock that a test can move, e.g. from one sync day to the next. Always in UTC, like the application
 * clock.
 */
public final class MutableClock extends Clock {

    private volatile Instant now;

    /**
     * Creates the clock.
     *
     * @param now the starting instant
     */
    public MutableClock(@NonNull Instant now) {
        this.now = now;
    }

    /**
     * Moves the clock to the given instant.
     *
     * @param instant the new current instant
     */
    public void set(@NonNull Instant instant) {
        now = instant;
    }

    /**
     * Moves the clock forward.
     *
     * @param duration how far
     */
    public void advance(@NonNull Duration duration) {
        now = now.plus(duration);
    }

    @Override
    public Instant instant() {
        return now;
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return Clock.fixed(now, zone);
    }
}
