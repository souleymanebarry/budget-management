package com.barry.budgetmanagement.recap;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Recap settings, bound from {@code recap.*}. Startup fails if a value is missing.
 *
 * @param mail sender and recipient of the recap email
 */
@Validated
@ConfigurationProperties("recap")
public record RecapProperties(@Valid @NotNull Mail mail) {

    /**
     * Addresses of the recap email. Not in the repository: set from the environment, or faked by the
     * "local" profile.
     *
     * @param from sender address
     * @param to   recipient address, the single user
     */
    public record Mail(@NotBlank @Email String from, @NotBlank @Email String to) {
    }
}
