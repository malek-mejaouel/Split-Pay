package com.splitpay.savings.messaging.payload;

import java.math.BigDecimal;
import java.util.UUID;

/** Donnees d'un evenement {@code goal.created}. */
public record GoalCreatedPayload(
        UUID goalId,
        UUID userId,
        String name,
        BigDecimal targetAmount
) {
}
