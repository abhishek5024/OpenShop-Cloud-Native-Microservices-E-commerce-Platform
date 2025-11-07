package com.openshop.orderservice.config;

import org.apache.camel.saga.CamelSagaService;
import org.apache.camel.saga.InMemorySagaService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration for Apache Camel Saga Support
 * Provides the necessary CamelSagaService bean for saga coordination
 */
@Configuration
public class CamelSagaConfig {

    /**
     * Provides an in-memory saga service for coordinating saga transactions.
     * This service tracks saga state and manages compensation logic.
     * 
     * @return InMemorySagaService instance
     */
    @Bean
    public CamelSagaService camelSagaService() {
        return new InMemorySagaService();
    }
}
