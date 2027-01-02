package com.splitpay.budget.config;

import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;

import java.util.concurrent.Executors;

/**
 * Le circuit breaker execute les appels Feign dans un autre thread : sans cette
 * propagation du SecurityContext, l'identite de l'appelant ne serait pas relayee
 * au user-service, qui repondrait 401 (meme configuration que savings-service).
 */
@Configuration
public class ResilienceConfig {

    @Bean
    Customizer<Resilience4JCircuitBreakerFactory> securityContextPropagatingExecutorCustomizer() {
        return factory -> {
            factory.configureExecutorService(
                    new DelegatingSecurityContextExecutorService(Executors.newCachedThreadPool()));
            factory.configureGroupExecutorService(
                    group -> new DelegatingSecurityContextExecutorService(Executors.newCachedThreadPool()));
        };
    }
}
