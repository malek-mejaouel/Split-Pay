package tn.esprit.splitpay.recurring.config;

import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration RabbitMQ : exchange topic {@code splitpay.events}, queue durable
 * {@code recurring.queue} avec dead-letter, convertisseur JSON.
 * <p>
 * L'exchange principal et la dead-letter exchange sont partages avec les autres
 * services (user, savings, notification) : ils doivent donc etre declares avec le
 * meme type (topic), sinon le broker refuse le second service
 * (PRECONDITION_FAILED).
 */
@Configuration
@RequiredArgsConstructor
public class RabbitConfig {

    private final RecurringProperties properties;

    /* ===================== Exchange principal ===================== */

    @Bean
    public TopicExchange recurringEventsExchange() {
        return new TopicExchange(properties.getRabbitmq().getExchange(), true, false);
    }

    /* ===================== Queue + binding ===================== */

    @Bean
    public Queue recurringQueue() {
        Map<String, Object> args = new HashMap<>();
        args.put("x-dead-letter-exchange", properties.getRabbitmq().getDeadLetterExchange());
        args.put("x-dead-letter-routing-key", properties.getRabbitmq().getDeadLetterRoutingKey());
        return QueueBuilder.durable(properties.getRabbitmq().getQueue())
                .withArguments(args)
                .build();
    }

    @Bean
    public Binding recurringBinding(Queue recurringQueue, TopicExchange recurringEventsExchange) {
        // recurring-service consomme expense.created (publie par le expense-service).
        return BindingBuilder.bind(recurringQueue)
                .to(recurringEventsExchange)
                .with(properties.getRabbitmq().getConsumeRoutingKey());
    }

    /* ===================== Dead-letter ===================== */

    @Bean
    public TopicExchange recurringDeadLetterExchange() {
        return new TopicExchange(properties.getRabbitmq().getDeadLetterExchange(), true, false);
    }

    @Bean
    public Queue recurringDeadLetterQueue() {
        return QueueBuilder.durable(properties.getRabbitmq().getDeadLetterQueue()).build();
    }

    @Bean
    public Binding recurringDeadLetterBinding(Queue recurringDeadLetterQueue,
                                              TopicExchange recurringDeadLetterExchange) {
        return BindingBuilder.bind(recurringDeadLetterQueue)
                .to(recurringDeadLetterExchange)
                .with(properties.getRabbitmq().getDeadLetterRoutingKey());
    }

    /* ===================== Serialisation JSON ===================== */

    @Bean
    public MessageConverter jsonMessageConverter() {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter();
        // Ignore la classe Java du producteur (entête __TypeId__), inconnue de ce service :
        // seul compte le type du paramètre de la méthode @RabbitListener.
        converter.setAlwaysConvertToInferredType(true);
        return converter;
    }
}
