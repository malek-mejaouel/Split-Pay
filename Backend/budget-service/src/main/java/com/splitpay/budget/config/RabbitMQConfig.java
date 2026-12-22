package com.splitpay.budget.config;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration RabbitMQ : exchange topic {@code splitpay.events}, queue durable
 * {@code budget.queue} avec dead-letter, une liaison par cle de routing consommee.
 * <p>
 * L'exchange principal et la dead-letter exchange sont partages avec les autres
 * services : ils doivent etre declares avec le meme type (topic), sinon le broker
 * refuse le second declarant (PRECONDITION_FAILED).
 */
@Configuration
@RequiredArgsConstructor
public class RabbitMQConfig {

    private final BudgetProperties properties;

    @Bean
    public TopicExchange budgetEventsExchange() {
        return new TopicExchange(properties.getRabbitmq().getExchange(), true, false);
    }

    @Bean
    public TopicExchange budgetDeadLetterExchange() {
        return new TopicExchange(properties.getRabbitmq().getDeadLetterExchange(), true, false);
    }

    @Bean
    public Queue budgetQueue() {
        Map<String, Object> args = new HashMap<>();
        args.put("x-dead-letter-exchange", properties.getRabbitmq().getDeadLetterExchange());
        args.put("x-dead-letter-routing-key", properties.getRabbitmq().getDeadLetterRoutingKey());
        return QueueBuilder.durable(properties.getRabbitmq().getQueue()).withArguments(args).build();
    }

    @Bean
    public Queue budgetDeadLetterQueue() {
        return QueueBuilder.durable(properties.getRabbitmq().getDeadLetterQueue()).build();
    }

    /** Une liaison par cle de routing consommee, plus la liaison de la dead-letter queue. */
    @Bean
    public Declarables budgetBindings(Queue budgetQueue,
                                      TopicExchange budgetEventsExchange,
                                      Queue budgetDeadLetterQueue,
                                      TopicExchange budgetDeadLetterExchange) {
        List<Declarable> bindings = new ArrayList<>();
        for (String key : properties.getRabbitmq().getRoutingKeys()) {
            Binding binding = BindingBuilder.bind(budgetQueue).to(budgetEventsExchange).with(key);
            bindings.add(binding);
        }
        bindings.add(BindingBuilder.bind(budgetDeadLetterQueue)
                .to(budgetDeadLetterExchange)
                .with(properties.getRabbitmq().getDeadLetterRoutingKey()));
        return new Declarables(bindings);
    }

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
