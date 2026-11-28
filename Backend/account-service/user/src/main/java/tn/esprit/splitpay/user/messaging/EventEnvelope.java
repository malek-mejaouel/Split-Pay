package tn.esprit.splitpay.user.messaging;

import java.time.Instant;
import java.util.UUID;

/**
 * Common envelope of every message on {@code splitpay.events}:
 * {eventId, type, occurredAt, producer, data}.
 * The {@code type} is also used as the routing key.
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
