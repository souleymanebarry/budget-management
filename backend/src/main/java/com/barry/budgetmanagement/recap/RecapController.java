package com.barry.budgetmanagement.recap;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Weekly recap, triggered by hand until it is scheduled (#41).
 */
@RestController
@RequestMapping("/api/recaps/weekly")
class RecapController {

    private final WeeklyRecapService recaps;

    RecapController(WeeklyRecapService recaps) {
        this.recaps = recaps;
    }

    /**
     * Returns the recap without sending it.
     *
     * @param week Monday of the week (ISO, {@code 2030-03-04}); by default the last complete week, Paris time
     * @return the recap; 400 if {@code week} is not a Monday
     */
    @GetMapping
    WeeklyRecap preview(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate week) {
        return recaps.of(weekOf(week));
    }

    /**
     * Computes the recap and sends it by email.
     *
     * @param week Monday of the week (ISO, {@code 2030-03-04}); by default the last complete week, Paris time
     * @return the recap sent; 400 if {@code week} is not a Monday, 503 if the mail server cannot be reached
     */
    @PostMapping("/send")
    WeeklyRecap send(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate week) {
        RecapWeek recapWeek = weekOf(week);
        try {
            return recaps.send(recapWeek);
        } catch (MailException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Recap not sent: mail server error", e);
        }
    }

    private RecapWeek weekOf(LocalDate monday) {
        if (monday == null) {
            return recaps.previous();
        }
        try {
            return RecapWeek.startingOn(monday);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
        }
    }
}
