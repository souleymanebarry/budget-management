package com.barry.budgetmanagement.consent;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class ConsentStatesTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2030-01-15T10:00:00Z"));
    private final ConsentStates states = new ConsentStates(clock);

    @Test
    void acceptsIssuedStateOnce() {
        String state = states.create();

        assertThat(state).matches("[A-Za-z0-9_-]{43}");
        assertThat(states.consume(state)).isTrue();
        assertThat(states.consume(state)).isFalse();
    }

    @Test
    void refusesUnknownMissingOrExpiredState() {
        String state = states.create();
        clock.now = clock.now.plus(ConsentStates.LIFETIME).plus(Duration.ofSeconds(1));

        assertThat(states.consume("fake-unknown-state")).isFalse();
        assertThat(states.consume(null)).isFalse();
        assertThat(states.consume(state)).isFalse();
    }

    @Test
    void issuesDifferentStates() {
        assertThat(states.create()).isNotEqualTo(states.create());
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
