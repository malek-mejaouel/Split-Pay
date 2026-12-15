package tn.esprit.splitpay.settlement.dev;

import org.springframework.amqp.core.AnonymousQueue;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * TEMPORARY, "dev" profile only: plays the Notification service. A private queue (exclusive, deleted when
 * the app stops) is bound to settlement.exchange with "debt.#"; {@link DevEventListener} records what arrives,
 * so the console can show every DebtPartiallyPaid / DebtSettled / DebtOverdue exactly as it left RabbitMQ.
 */
@Configuration
@Profile("dev")
public class DevEventCapture {

    @Bean
    AnonymousQueue devEventsQueue() {
        return new AnonymousQueue();
    }

    @Bean
    Binding devEventsBinding(AnonymousQueue devEventsQueue, TopicExchange settlementExchange) {
        return BindingBuilder.bind(devEventsQueue).to(settlementExchange).with("debt.#");
    }
}
