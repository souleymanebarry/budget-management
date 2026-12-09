package com.barry.budgetmanagement.categorization;

import lombok.extern.log4j.Log4j2;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Turns the refusals of corrections and rules into RFC 9457 problem details, for the PWA to show its own
 * text. Messages hold identifiers and statuses only, never bank data.
 *
 * <p>Limited to the categorization controllers: any other exception is a bug, answered with a 500.
 */
@Log4j2
@RestControllerAdvice(assignableTypes = {TransactionCategoryController.class, RuleController.class})
class CategorizationExceptionHandler {

    @ExceptionHandler(CategorizationNotFoundException.class)
    ProblemDetail notFound(CategorizationNotFoundException e) {
        log.info("Categorization request on a missing resource: {}", e.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(TransactionNotCorrectableException.class)
    ProblemDetail notCorrectable(TransactionNotCorrectableException e) {
        log.info("Correction refused: {}", e.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(InvalidRuleException.class)
    ProblemDetail invalidRule(InvalidRuleException e) {
        log.info("Rule refused: {}", e.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
