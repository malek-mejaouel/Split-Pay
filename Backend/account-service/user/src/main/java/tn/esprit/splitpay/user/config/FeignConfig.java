package tn.esprit.splitpay.user.config;

import feign.Retryer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Feign retry policy applied to the outgoing calls (values are milliseconds):
 * up to 3 attempts, backing off from 100ms to 1s. Connection and read timeouts
 * themselves are configured in application.yml
 * ({@code spring.cloud.openfeign.client.config.default}).
 */
@Configuration
public class FeignConfig {

    @Bean
    Retryer feignRetryer() {
        return new Retryer.Default(100L, 1000L, 3);
    }
}
