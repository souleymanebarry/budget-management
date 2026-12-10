package com.barry.budgetmanagement.recap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RecapWeekTest {

    @ParameterizedTest(name = "{0} UTC -> week of {1}")
    @CsvSource({
            // Wednesday: the week before the current one.
            "2026-12-09T10:00:00Z, 2026-11-30",
            // Sunday 23:30 in Paris: the current week is not over yet.
            "2026-12-13T22:30:00Z, 2026-11-30",
            // Monday 00:30 in Paris, still Sunday in UTC: the week that just ended.
            "2026-12-13T23:30:00Z, 2026-12-07",
            // Monday evening in Paris.
            "2026-12-14T18:00:00Z, 2026-12-07",
            // Across a year boundary.
            "2027-01-06T12:00:00Z, 2026-12-28"
    })
    void previousIsTheLastCompleteWeekInParis(Instant now, LocalDate expectedMonday) {
        RecapWeek week = RecapWeek.previous(Clock.fixed(now, ZoneOffset.UTC));

        assertThat(week.monday()).isEqualTo(expectedMonday);
        assertThat(week.sunday()).isEqualTo(expectedMonday.plusDays(6));
    }

    @Test
    void startsOnAMondayAndEndsOnTheNextSunday() {
        RecapWeek week = RecapWeek.startingOn(LocalDate.of(2026, 12, 7));

        assertThat(week.sunday()).isEqualTo(LocalDate.of(2026, 12, 13));
    }

    @Test
    void refusesAWeekNotStartingOnAMonday() {
        assertThatIllegalArgumentException().isThrownBy(() -> RecapWeek.startingOn(LocalDate.of(2026, 12, 8)));
    }

    @Test
    void refusesAWeekNotEndingOnTheNextSunday() {
        assertThatIllegalArgumentException().isThrownBy(
                () -> new RecapWeek(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 14)));
    }
}
