package tn.esprit.splitpay.recurring.dto;

import tn.esprit.splitpay.recurring.enums.OccurrenceStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record RecurringOccurrenceResponse(
        UUID id,
        UUID recurringExpenseId,
        LocalDate scheduledDate,
        BigDecimal amount,
        OccurrenceStatus status,
        String expenseId,
        String observations,
        Instant notifiedAt,
        Instant triggeredAt
) {
}
