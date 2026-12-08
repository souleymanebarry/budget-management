package com.barry.budgetmanagement.consent;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.AbstractApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/**
 * Plain-text answers of the consent flow, with texts from {@code messages.properties} in the language of the
 * request. Shared by {@link ConsentController} and {@link ConsentExceptionHandler}.
 */
@Component
class ConsentMessages {

    private static final ZoneId DISPLAY_ZONE = ZoneId.of("Europe/Paris");

    private final MessageSource messages;

    /**
     * Creates the messages.
     *
     * @param messages source of the texts, named because the application context is a {@link MessageSource} too
     */
    ConsentMessages(@Qualifier(AbstractApplicationContext.MESSAGE_SOURCE_BEAN_NAME) MessageSource messages) {
        this.messages = messages;
    }

    /**
     * Builds an answer. Errors end with the invitation to start the consent again.
     *
     * @param status HTTP status
     * @param key    key of the text in {@code messages.properties}
     * @param args   arguments of the text
     * @return the plain-text answer
     */
    ResponseEntity<String> answer(HttpStatus status, String key, Object... args) {
        Locale locale = LocaleContextHolder.getLocale();
        String text = messages.getMessage(key, args, locale);
        if (status.isError()) {
            text += " " + messages.getMessage("consent.restart", null, locale);
        }
        return ResponseEntity.status(status)
                .contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8))
                .body(text);
    }

    /**
     * Formats a date for display, in the Paris time zone and the pattern of the request language.
     *
     * @param instant the moment to show
     * @return the day, e.g. {@code 14/07/2030}
     */
    String date(Instant instant) {
        Locale locale = LocaleContextHolder.getLocale();
        DateTimeFormatter format = DateTimeFormatter.ofPattern(
                messages.getMessage("consent.date-pattern", null, locale), locale);
        return instant.atZone(DISPLAY_ZONE).toLocalDate().format(format);
    }
}
