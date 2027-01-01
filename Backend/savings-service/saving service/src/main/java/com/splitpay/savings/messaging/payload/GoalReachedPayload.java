package com.splitpay.savings.messaging.payload;

import java.math.BigDecimal;
import java.util.UUID;

/** Donnees d'un evenement {@code goal.reached}. */
public record GoalReachedPayload(
        UUID goalId,
        UUID userId,
        String name,
        BigDecimal targetAmount
) {
}
