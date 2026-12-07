package com.barry.budgetmanagement.bank.enablebanking;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Enable Banking settings, bound from {@code enable-banking.*}.
 *
 * <p>Sources, highest priority first: environment variables ({@code ENABLE_BANKING_APPLICATION_ID}…),
 * {@code enable-banking.properties}, {@code .env}, then the defaults below. Validated at startup: the
 * application refuses to start if a secret is missing.
 *
 * <p>The private key is referenced by its path only. Its content is never read here and never logged.
 *
 * @param applicationId  application id from the Enable Banking control panel, also the JWT key id
 * @param privateKeyPath path to the application's RSA private key, outside the repository
 * @param redirectUrl    URL the bank redirects to after the consent, registered for the application;
 *                       required, with no default as it differs per environment
 * @param apiBaseUrl     base URL of the Enable Banking API
 */
@Validated
@ConfigurationProperties("enable-banking")
public record EnableBankingProperties(
        @NotBlank String applicationId,
        @NotNull Path privateKeyPath,
        @NotNull URI redirectUrl,
        @NotNull @DefaultValue("https://api.enablebanking.com") URI apiBaseUrl) {

    /**
     * Checks that the private key path points to a readable file, without reading it.
     *
     * @return {@code true} if the file exists and is readable, or if the path is missing (reported elsewhere)
     */
    @AssertTrue(message = "must point to a readable private key file")
    boolean isPrivateKeyReadable() {
        // A missing path is already reported by @NotNull.
        return privateKeyPath == null
                || (Files.isRegularFile(privateKeyPath) && Files.isReadable(privateKeyPath));
    }

    /**
     * Describes the settings without the application id, to keep it out of logs and error messages.
     *
     * @return the settings, application id masked
     */
    @Override
    public String toString() {
        return "EnableBankingProperties[applicationId=***, privateKeyPath=" + privateKeyPath
                + ", redirectUrl=" + redirectUrl + ", apiBaseUrl=" + apiBaseUrl + "]";
    }
}
