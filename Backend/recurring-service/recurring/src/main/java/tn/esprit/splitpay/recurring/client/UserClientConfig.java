package tn.esprit.splitpay.recurring.client;

import feign.Feign;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Scope;

/**
 * Désactive le circuit breaker Feign pour {@link UserClient} uniquement : il exécuterait l'appel dans
 * un autre thread, sans le contexte de sécurité dont le relais du JWT a besoin.
 * Volontairement sans {@code @Configuration}, pour ne pas s'appliquer aux autres clients.
 */
public class UserClientConfig {
    @Bean
    @Scope("prototype")
    public Feign.Builder feignBuilder() {
        return Feign.builder();
    }
}
