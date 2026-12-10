package com.barry.budgetmanagement.recap;

import java.time.Clock;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds the weekly recap from the booked transactions stored in the database.
 */
@Service
@RequiredArgsConstructor
class WeeklyRecapService {

    private final RecapEntryRepository entries;
    private final Clock clock;

    /**
     * Returns the recap of the last complete week, Paris time.
     *
     * @return the recap
     */
    @Transactional(readOnly = true)
    WeeklyRecap previousWeek() {
        return of(RecapWeek.previous(clock));
    }

    /**
     * Returns the recap of the given week.
     *
     * @param week the week
     * @return the recap
     */
    @Transactional(readOnly = true)
    WeeklyRecap of(@NonNull RecapWeek week) {
        return WeeklyRecapCalculator.compute(week, entries.findBooked(week.monday(), week.sunday()));
    }
}
