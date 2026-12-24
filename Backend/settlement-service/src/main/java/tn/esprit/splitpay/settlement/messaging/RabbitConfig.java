package tn.esprit.splitpay.settlement.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.amqp.RabbitProperties;
import org.springframework.boot.autoconfigure.amqp.RabbitRetryTemplateCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.retry.policy.SimpleRetryPolicy;

import java.util.Map;

@Configuration
public class RabbitConfig {

    public static final String SETTLEMENT_EX = "settlement.exchange";
    public static final String EVENTS_EX = "splitpay.events";
    public static final String WALLET_EX = "wallet.exchange";
    public static final String DLX = "settlement.dlx";
    public static final String Q_SPLIT = "settlement.expense-split-confirmed.q";
    public static final String Q_WALLET = "settlement.wallet-transfer.q";

    public static final String RK_SPLIT_CONFIRMED = "expense.split.confirmed";
    public static final String RK_TRANSFER_COMPLETED = "wallet.transfer.completed";
    public static final String RK_TRANSFER_FAILED = "wallet.transfer.failed";
    public static final String RK_DEBT_PARTIALLY_PAID = "debt.partially-paid";
    public static final String RK_DEBT_SETTLED = "debt.settled";
    public static final String RK_DEBT_OVERDUE = "debt.overdue";

    @Bean TopicExchange settlementExchange() { return new TopicExchange(SETTLEMENT_EX); }
    /** Common exchange of the project, where Expense publishes. */
    @Bean TopicExchange eventsExchange()     { return new TopicExchange(EVENTS_EX); }
    @Bean TopicExchange walletExchange()     { return new TopicExchange(WALLET_EX); }
    @Bean DirectExchange deadLetterExchange() { return new DirectExchange(DLX); }

    @Bean Queue splitQueue() {
        return QueueBuilder.durable(Q_SPLIT).deadLetterExchange(DLX).deadLetterRoutingKey(Q_SPLIT).build();
    }
    @Bean Queue walletQueue() {
        return QueueBuilder.durable(Q_WALLET).deadLetterExchange(DLX).deadLetterRoutingKey(Q_WALLET).build();
    }
    @Bean Queue splitDlq()  { return QueueBuilder.durable(Q_SPLIT + ".dlq").build(); }
    @Bean Queue walletDlq() { return QueueBuilder.durable(Q_WALLET + ".dlq").build(); }

    @Bean Binding splitBinding() {
        return BindingBuilder.bind(splitQueue()).to(eventsExchange()).with(RK_SPLIT_CONFIRMED);
    }
    @Bean Binding walletCompletedBinding() {
        return BindingBuilder.bind(walletQueue()).to(walletExchange()).with(RK_TRANSFER_COMPLETED);
    }
    @Bean Binding walletFailedBinding() {
        return BindingBuilder.bind(walletQueue()).to(walletExchange()).with(RK_TRANSFER_FAILED);
    }
    @Bean Binding splitDlqBinding()  { return BindingBuilder.bind(splitDlq()).to(deadLetterExchange()).with(Q_SPLIT); }
    @Bean Binding walletDlqBinding() { return BindingBuilder.bind(walletDlq()).to(deadLetterExchange()).with(Q_WALLET); }

    /** Uses Spring Boot's ObjectMapper, so dates are ISO-8601 strings and unknown fields are ignored. */
    @Bean
    public MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(objectMapper);
        converter.setAlwaysConvertToInferredType(true); // ignore the producer's Java class name
        return converter;
    }

    /**
     * Keeps the max-attempts from application.yml, but never retries an
     * AmqpRejectAndDontRequeueException (invalid message): it goes straight to the DLQ.
     */
    @Bean
    RabbitRetryTemplateCustomizer noRetryForRejectedMessages(RabbitProperties properties) {
        int maxAttempts = properties.getListener().getSimple().getRetry().getMaxAttempts();
        return (target, template) -> {
            if (target == RabbitRetryTemplateCustomizer.Target.LISTENER) {
                template.setRetryPolicy(new SimpleRetryPolicy(maxAttempts,
                        Map.of(AmqpRejectAndDontRequeueException.class, false), true, true));
            }
        };
    }
}
