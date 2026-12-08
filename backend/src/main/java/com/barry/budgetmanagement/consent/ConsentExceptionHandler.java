package com.barry.budgetmanagement.consent;

import com.barry.budgetmanagement.bank.BankAccessException;
import com.barry.budgetmanagement.bank.BankRejectedException;
import lombok.extern.log4j.Log4j2;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Turns the failures of the consent flow into short plain-text answers holding no bank data.
 *
 * <p>Limited to {@link ConsentController}. Any other exception is a bug or a configuration error: it is left to
 * Spring and answered with a 500.
 */
@Log4j2
@RestControllerAdvice(assignableTypes = ConsentController.class)
class ConsentExceptionHandler {

    private final ConsentMessages messages;

    /**
     * Creates the handler.
     *
     * @param messages texts of the answers
     */
    ConsentExceptionHandler(ConsentMessages messages) {
        this.messages = messages;
    }

    /**
     * Answers a callback whose state was not issued here, was already used or has expired.
     *
     * @param e the rejection
     * @return a 400 asking to start again
     */
    @ExceptionHandler(InvalidConsentStateException.class)
    ResponseEntity<String> invalidState(InvalidConsentStateException e) {
        log.warn("Consent callback with an invalid state: {}", e.getMessage());
        return messages.answer(HttpStatus.BAD_REQUEST, "consent.invalid-link");
    }

    /**
     * Answers when the bank cannot be reached, at the start or at the callback.
     *
     * @param e the access failure
     * @return a 503 asking to start again later
     */
    @ExceptionHandler(BankAccessException.class)
    ResponseEntity<String> bankUnreachable(BankAccessException e) {
        log.warn("Consent flow stopped, bank unreachable: {}", e.getMessage());
        return messages.answer(HttpStatus.SERVICE_UNAVAILABLE, "consent.bank-unreachable");
    }

    /**
     * Answers a request the provider refused, e.g. an expired or already used code.
     *
     * @param e the refusal
     * @return a 502 asking to start again
     */
    @ExceptionHandler(BankRejectedException.class)
    ResponseEntity<String> bankRejected(BankRejectedException e) {
        log.warn("Consent not completed, code refused by the bank: {}", e.getMessage());
        return messages.answer(HttpStatus.BAD_GATEWAY, "consent.bank-rejected");
    }
}
