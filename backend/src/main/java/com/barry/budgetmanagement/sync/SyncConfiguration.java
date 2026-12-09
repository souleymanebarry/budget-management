package com.barry.budgetmanagement.sync;

import com.barry.budgetmanagement.bank.BankUnavailableException;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Wires the sync: settings, retries of the bank calls and the scheduled task.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties(SyncProperties.class)
class SyncConfiguration {


    SyncConfiguration() {
    }

    /**
     * Retries of the bank calls, on transient errors only: a rate limit (HTTP 429) waits for the next sync,
     * and an expired consent needs the user.
     *
     * @param properties number of retries and waits
     * @return the retry template
     */
    @Bean
    RetryTemplate syncRetryTemplate(SyncProperties properties) {
        SyncProperties.Retry retry = properties.retry();
        return new RetryTemplate(RetryPolicy.builder()
                .includes(BankUnavailableException.class)
                .maxRetries(retry.maxRetries())
                .delay(retry.delay())
                .multiplier(retry.multiplier())
                .build());
    }
}
