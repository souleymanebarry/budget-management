package com.barry.budgetmanagement.bank.enablebanking;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The bank the consent is asked for, bound from {@code enable-banking.aspsp.*} (set in application.yaml).
 * Not secret. Startup fails if a value is missing.
 *
 * @param name    exact name, or a fragment matching a single bank of the country in {@code GET /aspsps}
 * @param country ISO 3166 country code of the bank
 * @param psuType {@code personal} or {@code business}
 */
@Validated
@ConfigurationProperties("enable-banking.aspsp")
public record EnableBankingAspspProperties(
        @NotBlank String name,
        @NotBlank String country,
        @NotBlank String psuType) {
}