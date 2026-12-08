package com.barry.budgetmanagement.bank.enablebanking;

import com.barry.budgetmanagement.bank.BankAdapter;
import com.barry.budgetmanagement.bank.BankConsentProvider;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the Enable Banking adapter: settings, JWT factory and API client.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({EnableBankingProperties.class, EnableBankingAspspProperties.class})
class EnableBankingConfiguration {

    /**
     * Creates the configuration (instantiated by Spring).
     */
    EnableBankingConfiguration() {
    }

    /**
     * JWT factory.
     *
     * @param properties application id and private key path
     * @param clock      application clock
     * @return the factory
     */
    @Bean
    EnableBankingJwtFactory enableBankingJwtFactory(EnableBankingProperties properties, Clock clock) {
        return new EnableBankingJwtFactory(properties, clock);
    }

    /**
     * API client.
     *
     * @param properties API base URL
     * @param jwtFactory source of the bearer token
     * @param clock      application clock
     * @return the client
     */
    @Bean
    EnableBankingClient enableBankingClient(EnableBankingProperties properties, EnableBankingJwtFactory jwtFactory,
                                            Clock clock) {
        return new EnableBankingClient(properties, jwtFactory, clock);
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

    /**
     * Consent flow for the configured bank.
     *
     * @param client     API client
     * @param properties redirect URL
     * @param aspsp      bank to ask the consent for
     * @param clock      application clock
     * @return the flow, seen by the rest of the application as a {@link BankConsentProvider} only
     */
    @Bean
    BankConsentProvider enableBankingConsentProvider(EnableBankingClient client, EnableBankingProperties properties,
                                                     EnableBankingAspspProperties aspsp, Clock clock) {
        return new EnableBankingConsentProvider(client, properties, aspsp, clock);
    }
}
