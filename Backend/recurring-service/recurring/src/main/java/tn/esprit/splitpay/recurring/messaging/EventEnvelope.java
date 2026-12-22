package tn.esprit.splitpay.recurring.messaging;

import java.time.Instant;
import java.util.UUID;

/**
 * Enveloppe commune de tous les messages sur {@code splitpay.events} :
 * {eventId, type, occurredAt, producer, data}. Le {@code type} sert aussi de cle
 * de routing. Format identique a celui du user-service et du savings-service,
 * ce qui rend les evenements directement lisibles par le notification-service.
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
