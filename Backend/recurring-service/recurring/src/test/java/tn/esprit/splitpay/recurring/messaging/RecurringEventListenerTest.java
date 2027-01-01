package tn.esprit.splitpay.recurring.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import tn.esprit.splitpay.recurring.config.RabbitConfig;
import tn.esprit.splitpay.recurring.config.RecurringProperties;
import tn.esprit.splitpay.recurring.service.RecurringOccurrenceService;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class RecurringEventListenerTest {
    /** Passe par le vrai convertisseur, avec l'entête __TypeId__ que pose le expense-service. */
    private static JsonNode received(String body) {
        MessageProperties properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setHeader("__TypeId__", "com.splitpay.expense.messaging.EventEnvelope");
        properties.setInferredArgumentType(JsonNode.class);
        return (JsonNode) new RabbitConfig(new RecurringProperties()).jsonMessageConverter()
                .fromMessage(new Message(body.getBytes(StandardCharsets.UTF_8), properties));
    }

    @Test
    void forwardsExpenseCreatedToTheOccurrenceService() throws Exception {
        RecurringOccurrenceService occurrenceService = mock(RecurringOccurrenceService.class);
        RecurringEventListener listener = new RecurringEventListener(occurrenceService);

        UUID occurrenceId = UUID.randomUUID();
        UUID recurringId = UUID.randomUUID();
        UUID groupId = UUID.randomUUID();
        String body = """
                {
                  "eventId": "1",
                  "type": "expense.created",
                  "producer": "expense-service",
                  "data": {
                    "expenseId": 12,
                    "groupId": "%s",
                    "recurringId": "%s",
                    "occurrenceId": "%s"
                  }
                }
                """.formatted(groupId, recurringId, occurrenceId);

        listener.handleExpenseCreated(received(body));

        verify(occurrenceService).completeFromExpense(occurrenceId, recurringId, "12", groupId);
    }

    @Test
    void ignoresEventsWithoutRecurringId() throws Exception {
        RecurringOccurrenceService occurrenceService = mock(RecurringOccurrenceService.class);
        RecurringEventListener listener = new RecurringEventListener(occurrenceService);

        String body = """
                {
                  "type": "expense.created",
                  "data": { "expenseId": "exp-1" }
                }
                """;

        listener.handleExpenseCreated(received(body));

        verify(occurrenceService, never()).completeFromExpense(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }
}
