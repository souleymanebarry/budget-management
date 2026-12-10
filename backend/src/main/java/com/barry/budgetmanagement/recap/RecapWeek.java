package com.barry.budgetmanagement.recap;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import lombok.NonNull;

/**
 * A recap week, from Monday to Sunday, in the user's time zone.
 *
 * @param monday first day of the week
 * @param sunday last day of the week, included
 */
public record RecapWeek(@NonNull LocalDate monday, @NonNull LocalDate sunday) {

    /**
     * Time zone of the user: weeks start on Monday at midnight, Paris time, whatever the server clock.
     */
    static final ZoneId ZONE = ZoneId.of("Europe/Paris");

    /**
     * Creates a week.
     *
     * @throws IllegalArgumentException if {@code monday} is not a Monday or {@code sunday} is not the Sunday after it
     */
    public RecapWeek {
        if (monday.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new IllegalArgumentException("a recap week starts on a Monday: " + monday);
        }
        if (!sunday.equals(monday.plusDays(6))) {
            throw new IllegalArgumentException("a recap week ends on the Sunday after its Monday: " + sunday);
        }
    }

    /**
     * Returns the week starting on the given Monday.
     *
     * @param monday first day of the week
     * @return the week
     * @throws IllegalArgumentException if the date is not a Monday
     */
    public static RecapWeek startingOn(@NonNull LocalDate monday) {
        return new RecapWeek(monday, monday.plusDays(6));
    }

    /**
     * Returns the last complete week before today, Paris time: on a Monday, the week that just ended.
     *
     * @param clock the clock
     * @return the previous week
     */
    public static RecapWeek previous(@NonNull Clock clock) {
        LocalDate today = LocalDate.now(clock.withZone(ZONE));
        return startingOn(today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1));
    }
}
