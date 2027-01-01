package tn.esprit.splitpay.settlement.messaging.events;

import com.fasterxml.jackson.annotation.JsonAlias;

import java.time.Instant;
import java.util.UUID;

/**
 * Envelope {eventId, eventType, occurredAt, source, payload}. The aliases also read the common envelope of
 * {@code splitpay.events}: {eventId, type, occurredAt, producer, data}.
 */
public record EventEnvelope<T>(String eventId,
                               @JsonAlias("type") String eventType,
                               Instant occurredAt,
                               @JsonAlias("producer") String source,
                               @JsonAlias("data") T payload) {

    public static final String SOURCE = "settlement-service";

    public static <T> EventEnvelope<T> of(String eventType, T payload) {
        return new EventEnvelope<>(UUID.randomUUID().toString(), eventType, Instant.now(), SOURCE, payload);
    }
}
