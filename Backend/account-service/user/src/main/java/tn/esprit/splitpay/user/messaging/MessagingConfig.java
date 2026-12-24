package tn.esprit.splitpay.user.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topology of the account-service side of {@code splitpay.events}.
 * <p>
 * One durable queue bound to the single event this service consumes, plus a
 * dead-letter exchange/queue so a poisoned message never blocks the others.
 * Every name comes from configuration, so nothing is hardcoded twice.
 */
@Configuration
public class MessagingConfig {

    @Bean
    TopicExchange splitpayEventsExchange(@Value("${splitpay.events.exchange:splitpay.events}") String name) {
        return new TopicExchange(name, true, false);
    }

    @Bean
    TopicExchange splitpayDeadLetterExchange(
            @Value("${splitpay.events.dead-letter-exchange:splitpay.events.dlx}") String name) {
        return new TopicExchange(name, true, false);
    }

    @Bean
    Queue accountQueue(@Value("${splitpay.events.queue:account.queue}") String name,
                       @Value("${splitpay.events.dead-letter-exchange:splitpay.events.dlx}") String deadLetterExchange) {
        return QueueBuilder.durable(name)
                .deadLetterExchange(deadLetterExchange)
                .build();
    }

    @Bean
    Queue accountDeadLetterQueue(@Value("${splitpay.events.dead-letter-queue:account.queue.dlq}") String name) {
        return QueueBuilder.durable(name).build();
    }

    /**
     * Second queue, bound to {@code goal.reached} (published by savings-service).
     * A dedicated queue is required: two {@code @RabbitListener}s sharing one
     * queue would compete for messages and each could consume (and drop) the
     * other's event type.
     */
    @Bean
    Queue accountSavingsQueue(@Value("${splitpay.events.savings-queue:account.savings.queue}") String name,
                              @Value("${splitpay.events.dead-letter-exchange:splitpay.events.dlx}") String deadLetterExchange) {
        return QueueBuilder.durable(name)
                .deadLetterExchange(deadLetterExchange)
                .build();
    }

    @Bean
    Binding accountQueueBinding(@Qualifier("accountQueue") Queue accountQueue,
                                @Qualifier("splitpayEventsExchange") TopicExchange splitpayEventsExchange) {
        return BindingBuilder.bind(accountQueue)
                .to(splitpayEventsExchange)
                .with(EventTypes.WALLET_CREATED);
    }

    @Bean
    Binding accountSavingsQueueBinding(@Qualifier("accountSavingsQueue") Queue accountSavingsQueue,
                                       @Qualifier("splitpayEventsExchange") TopicExchange splitpayEventsExchange) {
        return BindingBuilder.bind(accountSavingsQueue)
                .to(splitpayEventsExchange)
                .with(EventTypes.GOAL_REACHED);
    }

    @Bean
    Binding accountDeadLetterBinding(@Qualifier("accountDeadLetterQueue") Queue accountDeadLetterQueue,
                                     @Qualifier("splitpayDeadLetterExchange") TopicExchange splitpayDeadLetterExchange) {
        return BindingBuilder.bind(accountDeadLetterQueue)
                .to(splitpayDeadLetterExchange)
                .with("#");
    }
}
