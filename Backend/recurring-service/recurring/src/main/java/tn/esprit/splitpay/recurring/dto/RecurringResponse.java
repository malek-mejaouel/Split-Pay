package tn.esprit.splitpay.recurring.dto;

import tn.esprit.splitpay.recurring.enums.Frequency;
import tn.esprit.splitpay.recurring.enums.SplitType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record RecurringResponse(
        UUID id,
        UUID groupId,
        UUID payerId,
        String title,
        String description,
        BigDecimal amount,
        String currency,
        SplitType splitType,
        Frequency frequency,
        LocalDate nextDueDate,
        boolean active,
        Instant createdAt
) {
}
