package com.barry.budgetmanagement.bank.enablebanking;

import com.barry.budgetmanagement.bank.BankAdapter;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the Enable Banking adapter: settings, JWT factory and API client.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(EnableBankingProperties.class)
class EnableBankingConfiguration {

    /**
     * Creates the configuration (instantiated by Spring).
     */
    EnableBankingConfiguration() {
    }

    /**
     * JWT factory, on the system clock.
     *
     * @param properties application id and private key path
     * @return the factory
     */
    @Bean
    EnableBankingJwtFactory enableBankingJwtFactory(EnableBankingProperties properties) {
        return new EnableBankingJwtFactory(properties, Clock.systemUTC());
    }

    /**
     * API client, on the system clock.
     *
     * @param properties API base URL
     * @param jwtFactory source of the bearer token
     * @return the client
     */
    @Bean
    EnableBankingClient enableBankingClient(EnableBankingProperties properties, EnableBankingJwtFactory jwtFactory) {
        return new EnableBankingClient(properties, jwtFactory, Clock.systemUTC());
    }

    /**
     * Adapter of the La Banque Postale current account, the only bank for now.
     *
     * @param client API client
     * @return the adapter, seen by the rest of the application as a {@link BankAdapter} only
     */
    @Bean
    BankAdapter enableBankingAdapter(EnableBankingClient client) {
        return new EnableBankingAdapter(client);
    }
}
