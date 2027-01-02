package tn.esprit.splitpay.user.config;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;

import java.time.Duration;
import java.util.concurrent.Executors;

/**
 * Resilience settings of the wallet-service call.
 * <p>
 * Uses the Spring Cloud CircuitBreaker API (Resilience4j under the hood) rather
 * than the {@code @CircuitBreaker} annotations: it is the API Spring Cloud ships
 * for this Boot generation, so there is no guessing about aspect registration.
 */
@Configuration
public class ResilienceConfig {

    public static final String WALLET_CIRCUIT_BREAKER = "walletService";

    @Bean
    Customizer<Resilience4JCircuitBreakerFactory> walletCircuitBreakerCustomizer() {
        return factory -> {
            // The call runs in another thread: without this the caller's JWT would not be relayed (401).
            factory.configureExecutorService(
                    new DelegatingSecurityContextExecutorService(Executors.newCachedThreadPool()));
            factory.configure(builder -> builder
                .circuitBreakerConfig(CircuitBreakerConfig.custom()
                        .slidingWindowSize(10)
                        .minimumNumberOfCalls(5)
                        .failureRateThreshold(50f)
                        .waitDurationInOpenState(Duration.ofSeconds(10))
                        .permittedNumberOfCallsInHalfOpenState(3)
                        .build())
                .timeLimiterConfig(TimeLimiterConfig.custom()
                        .timeoutDuration(Duration.ofSeconds(3))
                        .build()),
                WALLET_CIRCUIT_BREAKER);
        };
    }
}
