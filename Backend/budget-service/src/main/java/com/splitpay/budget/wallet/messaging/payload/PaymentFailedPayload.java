package com.splitpay.budget.wallet.messaging.payload;

import java.math.BigDecimal;
import java.util.UUID;

/** Data of {@code wallet.payment-failed}, consumed by notification-service. */
public record PaymentFailedPayload(
        UUID userId,
        BigDecimal amount,
        BigDecimal balance,
        String currency,
        String title,
        String reference
) {
}
