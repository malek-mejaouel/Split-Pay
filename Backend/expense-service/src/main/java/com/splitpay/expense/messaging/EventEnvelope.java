package com.splitpay.expense.messaging;

import java.time.Instant;
import java.util.UUID;

/**
 * Enveloppe commune de tous les messages sur {@code splitpay.events} :
 * {eventId, type, occurredAt, producer, data}. Le {@code type} sert aussi de routing key.
 */
public record EventEnvelope<T>(UUID eventId, String type, Instant occurredAt, String producer, T data) {

    public static final String PRODUCER = "expense-service";

    public static <T> EventEnvelope<T> of(String type, T data) {
        return new EventEnvelope<>(UUID.randomUUID(), type, Instant.now(), PRODUCER, data);
    }
}
