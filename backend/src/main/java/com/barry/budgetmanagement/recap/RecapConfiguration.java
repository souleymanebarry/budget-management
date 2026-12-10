package com.barry.budgetmanagement.recap;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the recap settings.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(RecapProperties.class)
class RecapConfiguration {
}
