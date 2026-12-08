package com.barry.budgetmanagement;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * System clock, injected wherever time matters so that tests can fix it.
 */
@Configuration(proxyBeanMethods = false)
class ClockConfiguration {

    /**
     * Returns the UTC system clock.
     *
     * @return the clock
     */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
