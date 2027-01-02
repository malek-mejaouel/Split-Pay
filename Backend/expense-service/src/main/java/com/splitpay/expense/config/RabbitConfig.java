package com.splitpay.expense.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    /** Evenements publies par Expense Service sur l'exchange commun {@code splitpay.events}. */
    public static final String RK_EXPENSE_CREATED = "expense.created";
    public static final String RK_EXPENSE_UPDATED = "expense.updated";
    public static final String RK_EXPENSE_CANCELLED = "expense.cancelled";
    public static final String RK_EXPENSE_SPLIT_CONFIRMED = "expense.split.confirmed";

    /** File d'attente ou Expense Service recoit GroupArchived. */
    public static final String GROUP_ARCHIVED_QUEUE = "expense.group-archived.queue";

    @Bean
    public TopicExchange splitpayEventsExchange(@Value("${app.rabbit.events-exchange:splitpay.events}") String name) {
        return new TopicExchange(name, true, false);
    }

    @Bean
    public TopicExchange groupExchange(@Value("${app.rabbit.group-exchange:group.exchange}") String name) {
        return new TopicExchange(name, true, false);
    }

    @Bean
    public Queue groupArchivedQueue() {
        return QueueBuilder.durable(GROUP_ARCHIVED_QUEUE).build();
    }

    @Bean
    public Binding groupArchivedBinding(Queue groupArchivedQueue,
                                        @Qualifier("groupExchange") TopicExchange groupExchange,
                                        @Value("${app.rabbit.group-archived-routing-key:group.archived}") String routingKey) {
        return BindingBuilder.bind(groupArchivedQueue).to(groupExchange).with(routingKey);
    }

    /**
     * Messages en JSON. Le type Java du message n'est PAS lu dans l'en-tete (il differe d'un service a l'autre) :
     * c'est le type du parametre de la methode @RabbitListener qui est utilise.
     */
    @Bean
    public MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(objectMapper);
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        typeMapper.setTrustedPackages("*");
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }
}
