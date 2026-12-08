package com.barry.budgetmanagement.consent;

import com.barry.budgetmanagement.consent.ConsentService.ConsentResult;
import lombok.extern.log4j.Log4j2;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Browser side of the consent flow: {@code /api/consents/start} redirects to the bank, which redirects back
 * to {@code /callback}, the path of the redirect URL registered at Enable Banking.
 *
 * <p>Answers are plain text and hold no bank data. Texts come from {@link ConsentMessages};
 * failures are answered by {@link ConsentExceptionHandler}.
 */
@Log4j2
@RestController
class ConsentController {

    private final ConsentService service;
    private final ConsentMessages messages;

    /**
     * Creates the controller.
     *
     * @param service  consent flow
     * @param messages texts of the answers
     */
    ConsentController(ConsentService service, ConsentMessages messages) {
        this.service = service;
        this.messages = messages;
    }

    /**
     * Starts a consent and redirects the browser to the bank.
     *
     * @return a redirect to the bank
     */
    @GetMapping("/api/consents/start")
    ResponseEntity<String> start() {
        return ResponseEntity.status(HttpStatus.FOUND).location(service.start()).build();
    }

    /**
     * Receives the redirect of the bank and records the consent.
     *
     * @param code  authorization code, absent if the user refused or the bank failed
     * @param state anti-forgery value issued by {@link #start()}
     * @param error error code of the bank, if any
     * @return a short plain-text message
     */
    @GetMapping("/callback")
    ResponseEntity<String> callback(@RequestParam(required = false) String code,
                                    @RequestParam(required = false) String state,
                                    @RequestParam(required = false) String error) {
        if (error != null || code == null) {
            log.warn("Consent refused or cancelled at the bank");
            return messages.answer(HttpStatus.BAD_REQUEST, "consent.refused-at-bank");
        }
        ConsentResult result = service.complete(code, state);
        return messages.answer(HttpStatus.OK, "consent.recorded",
                result.accounts(), messages.date(result.validUntil()));
    }
}
