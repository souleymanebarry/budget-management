package com.barry.budgetmanagement.bank.enablebanking;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Registers the Enable Banking adapter settings. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(EnableBankingProperties.class)
class EnableBankingConfiguration {
}
