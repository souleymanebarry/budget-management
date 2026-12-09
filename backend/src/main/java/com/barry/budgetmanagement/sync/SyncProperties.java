package com.barry.budgetmanagement.sync;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Sync settings, bound from {@code sync.*} (set in application.yaml). Startup fails if a value is missing.
 *
 * @param cron  schedule of the automatic sync, in the Paris time zone; {@code -} disables it
 * @param retry retries when the bank is temporarily unavailable
 */
@Validated
@ConfigurationProperties("sync")
public record SyncProperties(@NotBlank String cron, @Valid @NotNull Retry retry) {

    /**
     * Retries of a bank call that failed with a transient error (timeout, 5xx, connector down).
     *
     * @param maxRetries attempts after the first one; 0 disables the retries
     * @param delay      wait before the first retry
     * @param multiplier factor applied to the wait before each next retry
     */
    public record Retry(@PositiveOrZero int maxRetries, @NotNull Duration delay, @Positive double multiplier) {
    }
}
