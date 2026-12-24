package tn.esprit.splitpay.recurring.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tn.esprit.splitpay.recurring.service.RecurringOccurrenceService;

import java.io.IOException;
import java.util.UUID;

/**
 * Consomme {@code expense.created} (publie par le expense-service) pour mettre a
 * jour le statut de l'echeance correspondante (passage a COMPLETED et avancement
 * de la prochaine date).
 */
@Component
public class RecurringEventListener {
    private static final Logger LOGGER = LoggerFactory.getLogger(RecurringEventListener.class);
    private final ObjectMapper objectMapper;
    private final RecurringOccurrenceService occurrenceService;

    public RecurringEventListener(ObjectMapper objectMapper, RecurringOccurrenceService occurrenceService) {
        this.objectMapper = objectMapper;
        this.occurrenceService = occurrenceService;
    }

    @RabbitListener(queues = "${recurring.rabbitmq.queue:recurring.queue}")
    public void handleExpenseCreated(Message message) throws IOException {
        JsonNode event = objectMapper.readTree(message.getBody());
        JsonNode data = event.path("data").isObject() ? event.path("data") : event;
        UUID recurringId = optionalUuid(data, "recurringId");
        if (recurringId == null) {
            LOGGER.warn("Événement expense.created ignoré : recurringId absent");
            return;
        }
        occurrenceService.completeFromExpense(
                optionalUuid(data, "occurrenceId"),
                recurringId,
                optionalText(data, "expenseId"));
    }

    private UUID optionalUuid(JsonNode node, String field) {
        String text = optionalText(node, field);
        return text == null ? null : UUID.fromString(text);
    }

    private String optionalText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() || value.asText().isBlank() ? null : value.asText();
    }
}
