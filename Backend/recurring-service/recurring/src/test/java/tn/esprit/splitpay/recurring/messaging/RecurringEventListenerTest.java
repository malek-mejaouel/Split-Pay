package tn.esprit.splitpay.recurring.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import tn.esprit.splitpay.recurring.service.RecurringOccurrenceService;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class RecurringEventListenerTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void forwardsExpenseCreatedToTheOccurrenceService() throws Exception {
        RecurringOccurrenceService occurrenceService = mock(RecurringOccurrenceService.class);
        RecurringEventListener listener = new RecurringEventListener(objectMapper, occurrenceService);

        UUID occurrenceId = UUID.randomUUID();
        UUID recurringId = UUID.randomUUID();
        String body = """
                {
                  "eventId": "1",
                  "type": "expense.created",
                  "producer": "expense-service",
                  "data": {
                    "expenseId": "exp-1",
                    "recurringId": "%s",
                    "occurrenceId": "%s"
                  }
                }
                """.formatted(recurringId, occurrenceId);

        listener.handleExpenseCreated(new Message(body.getBytes(StandardCharsets.UTF_8)));

        verify(occurrenceService).completeFromExpense(occurrenceId, recurringId, "exp-1");
    }

    @Test
    void ignoresEventsWithoutRecurringId() throws Exception {
        RecurringOccurrenceService occurrenceService = mock(RecurringOccurrenceService.class);
        RecurringEventListener listener = new RecurringEventListener(objectMapper, occurrenceService);

        String body = """
                {
                  "type": "expense.created",
                  "data": { "expenseId": "exp-1" }
                }
                """;

        listener.handleExpenseCreated(new Message(body.getBytes(StandardCharsets.UTF_8)));

        verify(occurrenceService, never()).completeFromExpense(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }
}
