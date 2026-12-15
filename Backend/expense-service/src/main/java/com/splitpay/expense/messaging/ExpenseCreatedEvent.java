package com.splitpay.expense.messaging;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/** Evenement metier publie a la creation d'une depense (consomme par Recurring et Budget). Routing key : expense.created */
public record ExpenseCreatedEvent(
        String eventId,
        String eventType,
        LocalDateTime occurredAt,
        Long expenseId,
        UUID groupId,
        UUID payerId,
        String title,
        BigDecimal amount,
        String category,
        LocalDate expenseDate,
        Long recurringOccurrenceId) {
}
