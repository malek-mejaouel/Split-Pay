package com.splitpay.expense.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.splitpay.expense.domain.Expense;
import com.splitpay.expense.domain.ExpenseShare;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** Verifie le contrat lu par Recurring, Settlement et Budget : exchange, routing key, enveloppe et contenu. */
class ExpenseEventPublisherTest {

    private static final String EXCHANGE = "splitpay.events";

    private final RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
    private final ExpenseEventPublisher publisher = new ExpenseEventPublisher(rabbitTemplate, EXCHANGE);
    /** Meme reglage des dates que l'ObjectMapper de Spring Boot. */
    private final ObjectMapper json = Jackson2ObjectMapperBuilder.json()
            .featuresToDisable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    @Test
    void expenseCreatedCarriesTheRecurringIds() {
        Expense expense = expense();

        publisher.publishExpenseCreated(expense);

        JsonNode event = sent("expense.created");
        assertEnvelope(event, "expense.created");
        assertEquals(expense.getRecurringId().toString(), event.at("/data/recurringId").asText());
        assertEquals(expense.getOccurrenceId().toString(), event.at("/data/occurrenceId").asText());
        assertEquals(expense.getGroupId().toString(), event.at("/data/groupId").asText());
    }

    @Test
    void splitConfirmedCarriesTheShares() {
        Expense expense = expense();
        UUID member = UUID.randomUUID();
        ExpenseShare share = new ExpenseShare();
        share.setMemberId(member);
        share.setAmountDue(new BigDecimal("12.50"));
        expense.getShares().add(share);

        publisher.publishSplitConfirmed(expense);

        JsonNode event = sent("expense.split.confirmed");
        assertEnvelope(event, "expense.split.confirmed");
        assertEquals("Loyer", event.at("/data/title").asText());
        assertEquals(member.toString(), event.at("/data/shares/0/memberId").asText());
        assertEquals(12.5, event.at("/data/shares/0/amountDue").asDouble());
    }

    @Test
    void updatedAndCancelledCarryWhatBudgetNeeds() {
        publisher.publishExpenseUpdated(expense(), new BigDecimal("10.00"), "food", LocalDate.of(2026, 11, 30));
        publisher.publishExpenseCancelled(expense());

        JsonNode updated = sent("expense.updated");
        assertEnvelope(updated, "expense.updated");
        assertEquals("recurring", updated.at("/data/category").asText());
        assertEquals("food", updated.at("/data/previousCategory").asText());
        assertEquals(10.0, updated.at("/data/previousAmount").asDouble());
        assertEquals("2026-11-30", updated.at("/data/previousExpenseDate").asText());

        JsonNode cancelled = sent("expense.cancelled");
        assertEnvelope(cancelled, "expense.cancelled");
        assertEquals(25.0, cancelled.at("/data/amount").asDouble());
        assertEquals("2026-12-01", cancelled.at("/data/expenseDate").asText());
    }

    @Test
    void theWalletKnowsWhomToCharge() {
        Expense expense = expense();
        expense.setPaidFromWallet(true);

        publisher.publishExpenseCreated(expense);
        publisher.publishExpenseUpdated(expense, new BigDecimal("10.00"), "recurring", LocalDate.of(2026, 12, 1));

        for (String type : new String[]{"expense.created", "expense.updated"}) {
            JsonNode event = sent(type);
            assertTrue(event.at("/data/paidFromWallet").asBoolean());
            assertEquals(expense.getPayerId().toString(), event.at("/data/payerId").asText());
            assertEquals("Loyer", event.at("/data/title").asText());
            assertEquals(expense.getRecurringId().toString(), event.at("/data/recurringId").asText());
        }
    }

    @Test
    void nothingIsSentBeforeTheCommit() {
        TransactionSynchronizationManager.initSynchronization();
        try {
            publisher.publishExpenseCreated(expense());
            verifyNoInteractions(rabbitTemplate);
            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
            verify(rabbitTemplate).convertAndSend(eq(EXCHANGE), eq("expense.created"), any(Object.class));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void aBrokerOutageDoesNotFailTheExpense() {
        doThrow(new IllegalStateException("broker down"))
                .when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class));

        assertDoesNotThrow(() -> publisher.publishExpenseCreated(expense()));
    }

    private JsonNode sent(String routingKey) {
        ArgumentCaptor<Object> message = ArgumentCaptor.forClass(Object.class);
        verify(rabbitTemplate).convertAndSend(eq(EXCHANGE), eq(routingKey), message.capture());
        return json.valueToTree(message.getValue());
    }

    private static void assertEnvelope(JsonNode event, String type) {
        assertDoesNotThrow(() -> UUID.fromString(event.get("eventId").asText()));
        assertDoesNotThrow(() -> Instant.parse(event.get("occurredAt").asText()));
        assertEquals(type, event.get("type").asText());
        assertEquals("expense-service", event.get("producer").asText());
        assertTrue(event.get("data").isObject());
    }

    private static Expense expense() {
        Expense expense = new Expense();
        expense.setGroupId(UUID.randomUUID());
        expense.setPayerId(UUID.randomUUID());
        expense.setTitle("Loyer");
        expense.setAmount(new BigDecimal("25.00"));
        expense.setCategory("recurring");
        expense.setExpenseDate(LocalDate.of(2026, 12, 1));
        expense.setRecurringId(UUID.randomUUID());
        expense.setOccurrenceId(UUID.randomUUID());
        return expense;
    }
}
