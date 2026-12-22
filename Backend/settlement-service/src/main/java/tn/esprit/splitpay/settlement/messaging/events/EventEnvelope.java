package tn.esprit.splitpay.settlement.messaging.events;

import java.time.Instant;
import java.util.UUID;

/** Envelope shared by every service: {eventId, eventType, occurredAt, source, payload}. */
public record EventEnvelope<T>(String eventId, String eventType, Instant occurredAt, String source, T payload) {

    public static final String SOURCE = "settlement-service";

    public static <T> EventEnvelope<T> of(String eventType, T payload) {
        return new EventEnvelope<>(UUID.randomUUID().toString(), eventType, Instant.now(), SOURCE, payload);
    }
}
