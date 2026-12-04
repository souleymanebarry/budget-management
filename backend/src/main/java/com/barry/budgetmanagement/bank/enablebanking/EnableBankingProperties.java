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
 */
@Validated
@ConfigurationProperties("enable-banking")
public record EnableBankingProperties(
        @NotBlank String applicationId,
        @NotNull Path privateKeyPath,
        @NotNull @DefaultValue("https://localhost:8443/callback") URI redirectUrl,
        @NotNull @DefaultValue("https://api.enablebanking.com") URI apiBaseUrl) {

    @AssertTrue(message = "must point to a readable private key file")
    boolean isPrivateKeyReadable() {
        // A missing path is already reported by @NotNull.
        return privateKeyPath == null
                || (Files.isRegularFile(privateKeyPath) && Files.isReadable(privateKeyPath));
    }

    /** Keeps the application id out of logs and error messages. */
    @Override
    public String toString() {
        return "EnableBankingProperties[applicationId=***, privateKeyPath=" + privateKeyPath
                + ", redirectUrl=" + redirectUrl + ", apiBaseUrl=" + apiBaseUrl + "]";
    }
}
