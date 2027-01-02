package com.splitpay.budget.wallet.messaging.payload;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Message read by settlement-service: its envelope is {eventId, eventType, occurredAt, source, payload}. */
public record TransferResultEvent(
        String eventId,
        String eventType,
        Instant occurredAt,
        String source,
        Payload payload
) {

    public record Payload(String transactionId, String reference, BigDecimal amount, Instant completedAt,
                          String reason) {
    }

    public static TransferResultEvent completed(UUID transactionId, String reference, BigDecimal amount,
                                                Instant completedAt) {
        return of("WalletTransferCompleted",
                new Payload(transactionId.toString(), reference, amount, completedAt, null));
    }

    public static TransferResultEvent failed(String reference, BigDecimal amount, String reason) {
        return of("WalletTransferFailed", new Payload(null, reference, amount, null, reason));
    }

    private static TransferResultEvent of(String eventType, Payload payload) {
        return new TransferResultEvent(UUID.randomUUID().toString(), eventType, Instant.now(), "budget-service",
                payload);
    }
}
