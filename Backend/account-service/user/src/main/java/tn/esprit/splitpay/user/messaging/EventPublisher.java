package tn.esprit.splitpay.user.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;

/**
 * Publishes domain events on {@code splitpay.events}.
 * <p>
 * Two guarantees:
 * <ul>
 *   <li>the message is only sent once the surrounding transaction has committed,
 *       so subscribers never see an event for rolled-back data;</li>
 *   <li>a broker outage never fails the HTTP request - the failure is logged and
 *       the API still answers.</li>
 * </ul>
 */
@Component
public class EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(EventPublisher.class);

    private final ApplicationEventPublisher applicationEventPublisher;
    private final RabbitTemplate rabbitTemplate;
    private final JsonMapper jsonMapper;
    private final String exchange;
    private final String producer;

    public EventPublisher(ApplicationEventPublisher applicationEventPublisher,
                          RabbitTemplate rabbitTemplate,
                          JsonMapper jsonMapper,
                          @Value("${splitpay.events.exchange:splitpay.events}") String exchange,
                          @Value("${splitpay.events.producer:account-service}") String producer) {
        this.applicationEventPublisher = applicationEventPublisher;
        this.rabbitTemplate = rabbitTemplate;
        this.jsonMapper = jsonMapper;
        this.exchange = exchange;
        this.producer = producer;
    }

    /**
     * Call this from inside a transactional service method: the event is
     * actually sent after the commit (or immediately if there is no transaction).
     */
    public void publish(String type, Object payload) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            applicationEventPublisher.publishEvent(new PendingEvent(type, payload));
        } else {
            send(type, payload);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTransactionCommitted(PendingEvent event) {
        send(event.type(), event.payload());
    }

    private void send(String type, Object payload) {
        EventEnvelope<Object> envelope = EventEnvelope.of(type, producer, payload);
        try {
            byte[] body = jsonMapper.writeValueAsBytes(envelope);

            MessageProperties properties = new MessageProperties();
            properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            properties.setContentEncoding(StandardCharsets.UTF_8.name());
            properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            properties.setMessageId(envelope.eventId().toString());
            properties.setType(type);

            rabbitTemplate.send(exchange, type, new Message(body, properties));
            log.debug("Published {} event {}", type, envelope.eventId());
        } catch (Exception ex) {
            // Deliberate: RabbitMQ being down must not break the API.
            log.warn("Could not publish {} event {}: {}", type, envelope.eventId(), ex.getMessage());
        }
    }

    /** Internal hop used to defer the real send until after the commit. */
    public record PendingEvent(String type, Object payload) {
    }
}
