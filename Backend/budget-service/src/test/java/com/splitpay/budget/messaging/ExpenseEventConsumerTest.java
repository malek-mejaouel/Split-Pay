package com.splitpay.budget.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.splitpay.budget.entity.Budget;
import com.splitpay.budget.entity.BudgetCategory;
import com.splitpay.budget.repository.BudgetCategoryRepository;
import com.splitpay.budget.repository.BudgetRepository;
import com.splitpay.budget.repository.ProcessedEventRepository;
import com.splitpay.budget.service.SpendingTrackingService;
import com.splitpay.budget.service.ThresholdNotifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Messages tels que les publie expense-service -> cumul des categories et alertes. */
class ExpenseEventConsumerTest {

    private static final UUID GROUP = UUID.randomUUID();

    private final BudgetRepository budgets = mock(BudgetRepository.class);
    private final BudgetCategoryRepository categories = mock(BudgetCategoryRepository.class);
    private final ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
    private final EventPublisher publisher = mock(EventPublisher.class);
    private final ExpenseEventConsumer consumer = new ExpenseEventConsumer(
            new ObjectMapper().registerModule(new JavaTimeModule()), processed,
            new SpendingTrackingService(budgets, categories, new ThresholdNotifier(publisher)));

    private final BudgetCategory food = category("Food");
    private final BudgetCategory transport = category("Transport");

    @BeforeEach
    void budget() {
        Budget budget = new Budget();
        budget.setId(UUID.randomUUID());
        budget.setGroupId(GROUP);
        budget.setAlertThresholdPercent(80);
        when(budgets.findActiveCovering(eq(GROUP), any())).thenReturn(Optional.of(budget));
        when(categories.findForUpdate(any(), argThat("food"::equalsIgnoreCase))).thenReturn(Optional.of(food));
        when(categories.findForUpdate(any(), argThat("transport"::equalsIgnoreCase))).thenReturn(Optional.of(transport));
    }

    @Test
    void createdThenCancelledGoesBackToZero() {
        send("expense.created", data("30.00", "food"));
        assertThat(food.getSpentAmount()).isEqualByComparingTo("30");

        send("expense.cancelled", data("30.00", "food"));
        assertThat(food.getSpentAmount()).isEqualByComparingTo("0");
    }

    @Test
    void anUpdatedAmountAppliesTheDifferenceWithoutASecondAlert() {
        send("expense.created", data("85.00", "food"));
        send("expense.updated", data("90.00", "food") + previous("85.00", "food"));

        assertThat(food.getSpentAmount()).isEqualByComparingTo("90");
        verify(publisher, times(1)).publish(eq(EventTypes.BUDGET_THRESHOLD_REACHED), any());
    }

    @Test
    void anUpdatedCategoryMovesTheAmount() {
        send("expense.created", data("20.00", "food"));
        send("expense.updated", data("25.00", "transport") + previous("20.00", "food"));

        assertThat(food.getSpentAmount()).isEqualByComparingTo("0");
        assertThat(transport.getSpentAmount()).isEqualByComparingTo("25");
    }

    @Test
    void aRedeliveredEventIsIgnored() {
        when(processed.existsById(any())).thenReturn(true);
        send("expense.created", data("30.00", "food"));
        assertThat(food.getSpentAmount()).isEqualByComparingTo("0");
    }

    private void send(String type, String data) {
        String json = """
                {"eventId":"%s","type":"%s","occurredAt":"2026-12-10T14:30:00Z","producer":"expense-service",
                 "data":{"expenseId":12,%s}}""".formatted(UUID.randomUUID(), type, data);
        consumer.onMessage(new Message(json.getBytes(StandardCharsets.UTF_8), new MessageProperties()));
    }

    private static String data(String amount, String category) {
        return "\"groupId\":\"%s\",\"amount\":%s,\"category\":\"%s\",\"expenseDate\":\"2026-12-10\""
                .formatted(GROUP, amount, category);
    }

    private static String previous(String amount, String category) {
        return ",\"previousAmount\":%s,\"previousCategory\":\"%s\",\"previousExpenseDate\":\"2026-12-10\""
                .formatted(amount, category);
    }

    private static BudgetCategory category(String name) {
        BudgetCategory category = new BudgetCategory();
        category.setCategoryName(name);
        category.setAllocatedAmount(new BigDecimal("100.00"));
        return category;
    }
}
