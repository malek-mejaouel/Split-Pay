package com.splitpay.savings.config;

import java.util.concurrent.Executors;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;

/**
 * Makes the circuit breaker worker threads inherit the caller's
 * {@link org.springframework.security.core.context.SecurityContext}.
 * <p>
 * Spring Cloud CircuitBreaker offloads every protected call (including the
 * Feign clients) to a thread pool, and the {@code SecurityContextHolder} is
 * thread-local. Without this, the {@code FeignJwtRelayInterceptor} running on
 * the worker thread sees no authentication and the downstream services answer
 * 401. Feign resolves its circuit breaker through
 * {@code create(id, groupName)}, which uses the <em>group</em> executor, so the
 * group factory has to be wrapped too.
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
