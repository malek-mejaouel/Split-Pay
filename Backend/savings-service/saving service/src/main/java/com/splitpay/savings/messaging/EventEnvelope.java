package com.splitpay.savings.messaging;

import java.time.Instant;
import java.util.UUID;

/**
 * Enveloppe commune de tous les messages sur {@code splitpay.events} :
 * {eventId, type, occurredAt, producer, data}. Le {@code type} sert aussi de cle
 * de routing. Format identique a celui du user-service.
 */
public record EventEnvelope<T>(
        UUID eventId,
        String type,
        Instant occurredAt,
        String producer,
        T data
) {

    public static <T> EventEnvelope<T> of(String type, String producer, T data) {
        return new EventEnvelope<>(UUID.randomUUID(), type, Instant.now(), producer, data);
    }
}
