package com.barry.budgetmanagement.recap;

import java.time.Clock;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds the weekly recap from the booked transactions stored in the database, and sends it by email.
 */
@Service
@RequiredArgsConstructor
class WeeklyRecapService {

    private final RecapEntryRepository entries;
    private final RecapEmail email;
    private final RecapMailer mailer;
    private final Clock clock;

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

    /**
     * Computes the recap of the given week and sends it by email. No transaction held while sending: the
     * entries are read in the repository's own.
     *
     * @param week the week
     * @return the recap sent
     * @throws IllegalStateException if no mail server is configured
     * @throws org.springframework.mail.MailException if the mail server refuses or cannot be reached
     */
    WeeklyRecap send(@NonNull RecapWeek week) {
        WeeklyRecap recap = WeeklyRecapCalculator.compute(week, entries.findBooked(week.monday(), week.sunday()));
        mailer.send(email.subject(recap), email.body(recap));
        return recap;
    }

    /**
     * Returns the last complete week, Paris time.
     *
     * @return the previous week
     */
    RecapWeek previous() {
        return RecapWeek.previous(clock);
    }
}
