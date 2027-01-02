package com.splitpay.budget.wallet.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Table d'idempotence cote consommateur : un evenement dont l'id est deja
 * present a ete traite et doit etre ignore, ce qui rend les redeliveries RabbitMQ
 * inoffensives.
 */
@Entity
@Table(name = "wallet_processed_events")
@Getter
@Setter
@NoArgsConstructor
public class WalletProcessedEvent {

    /** Le champ "eventId" de l'enveloppe consommee. */
    @Id
    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt;

    public WalletProcessedEvent(UUID eventId, Instant processedAt) {
        this.eventId = eventId;
        this.processedAt = processedAt;
    }
}
