package com.splitpay.budget.wallet.config;

import com.splitpay.budget.wallet.messaging.WalletEventTypes;
import java.util.ArrayList;
import java.util.List;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Queue of the wallet, and the exchange settlement-service listens to. The shared exchanges are the ones
 * declared by {@link com.splitpay.budget.config.RabbitMQConfig}. The wallet has its own queue: budgets and
 * wallet each get their copy of an expense event, and a failure on one side does not hold the other back.
 */
@Configuration
public class WalletRabbitConfig {

    /** Where settlement-service listens for the result of a debt repayment. */
    public static final String WALLET_EXCHANGE = "wallet.exchange";
    public static final String QUEUE = "wallet.queue";

    private static final String DEAD_LETTER_QUEUE = "wallet.queue.dlq";
    private static final String DEAD_LETTER_KEY = "wallet.dead";

    @Bean
    public TopicExchange walletExchange() {
        return new TopicExchange(WALLET_EXCHANGE, true, false);
    }

    @Bean
    public Queue walletQueue(@Qualifier("budgetDeadLetterExchange") TopicExchange deadLetterExchange) {
        return QueueBuilder.durable(QUEUE)
                .deadLetterExchange(deadLetterExchange.getName())
                .deadLetterRoutingKey(DEAD_LETTER_KEY)
                .build();
    }

    @Bean
    public Queue walletDeadLetterQueue() {
        return QueueBuilder.durable(DEAD_LETTER_QUEUE).build();
    }

    @Bean
    public Declarables walletBindings(@Qualifier("walletQueue") Queue queue,
                                      @Qualifier("walletDeadLetterQueue") Queue deadLetterQueue,
                                      @Qualifier("budgetEventsExchange") TopicExchange eventsExchange,
                                      @Qualifier("budgetDeadLetterExchange") TopicExchange deadLetterExchange) {
        List<Declarable> bindings = new ArrayList<>();
        for (String key : WalletEventTypes.CONSUMED) {
            bindings.add(BindingBuilder.bind(queue).to(eventsExchange).with(key));
        }
        bindings.add(BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange).with(DEAD_LETTER_KEY));
        return new Declarables(bindings);
    }
}
