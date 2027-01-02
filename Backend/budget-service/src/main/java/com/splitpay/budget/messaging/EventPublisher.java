package com.splitpay.budget.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import lombok.extern.slf4j.Slf4j;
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

/**
 * Publie les evenements de domaine sur {@code splitpay.events}.
 * <p>
 * Deux garanties, identiques au user-service :
 * <ul>
 *   <li>le message n'est emis qu'apres le commit de la transaction englobante :
 *       aucun abonne ne voit un evenement pour des donnees annulees ;</li>
 *   <li>une panne du broker ne fait jamais echouer la requete HTTP (log + abandon).</li>
 * </ul>
 */
@Component
@Slf4j
public class EventPublisher {

    private final ApplicationEventPublisher applicationEventPublisher;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    private final String exchange;
    private final String producer;

    public EventPublisher(ApplicationEventPublisher applicationEventPublisher,
                          RabbitTemplate rabbitTemplate,
                          ObjectMapper objectMapper,
                          @Value("${budget.rabbitmq.exchange:splitpay.events}") String exchange,
                          @Value("${budget.events.producer:budget-service}") String producer) {
        this.applicationEventPublisher = applicationEventPublisher;
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
        this.exchange = exchange;
        this.producer = producer;
    }

    /**
     * A appeler depuis une methode de service transactionnelle : l'evenement est
     * reellement emis apres le commit (ou immediatement hors transaction).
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
        sendNow(exchange, type, envelope.eventId().toString(), envelope);
    }

    /**
     * Emet immediatement un message deja construit sur un autre exchange (resultat d'un
     * remboursement, pour settlement-service). A appeler hors transaction, une fois le commit fait.
     */
    public void sendNow(String targetExchange, String routingKey, String messageId, Object message) {
        try {
            byte[] body = objectMapper.writeValueAsBytes(message);

            MessageProperties properties = new MessageProperties();
            properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            properties.setContentEncoding(StandardCharsets.UTF_8.name());
            properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            properties.setMessageId(messageId);
            properties.setType(routingKey);

            rabbitTemplate.send(targetExchange, routingKey, new Message(body, properties));
            log.debug("Published {} event {}", routingKey, messageId);
        } catch (Exception ex) {
            // Volontaire : un RabbitMQ indisponible ne doit pas casser l'API.
            log.warn("Could not publish {} event {}: {}", routingKey, messageId, ex.getMessage());
        }
    }

    /** Hop interne servant a differer l'emission reelle apres le commit. */
    public record PendingEvent(String type, Object payload) {
    }
}
