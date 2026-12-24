package tn.esprit.splitpay.recurring.messaging;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import tn.esprit.splitpay.recurring.config.RecurringProperties;
import tn.esprit.splitpay.recurring.entity.RecurringExpense;
import tn.esprit.splitpay.recurring.entity.RecurringOccurrence;

/**
 * Publie l'evenement {@code RecurringOccurrenceReady} sur {@code splitpay.events}.
 * <p>
 * Le message est encapsule dans l'{@link EventEnvelope} commune au projet, afin
 * d'etre directement exploitable par le notification-service.
 */
@Component
public class RecurringEventPublisher {
    private final RabbitTemplate rabbitTemplate;
    private final RecurringProperties properties;

    public RecurringEventPublisher(RabbitTemplate rabbitTemplate, RecurringProperties properties) {
        this.rabbitTemplate = rabbitTemplate;
        this.properties = properties;
    }

    public void publishOccurrenceReady(RecurringExpense recurring, RecurringOccurrence occurrence) {
        java.math.BigDecimal amount =
                occurrence.getAmount() != null ? occurrence.getAmount() : recurring.getAmount();
        RecurringOccurrenceReady payload = new RecurringOccurrenceReady(
                occurrence.getId(),
                recurring.getId(),
                recurring.getGroupId(),
                recurring.getPayerId(),
                recurring.getTitle(),
                amount,
                recurring.getCurrency(),
                occurrence.getScheduledDate()
        );
        String routingKey = properties.getRabbitmq().getPublishRoutingKey();
        EventEnvelope<RecurringOccurrenceReady> envelope =
                EventEnvelope.of(routingKey, properties.getEvents().getProducer(), payload);
        rabbitTemplate.convertAndSend(properties.getRabbitmq().getExchange(), routingKey, envelope);
    }
}
