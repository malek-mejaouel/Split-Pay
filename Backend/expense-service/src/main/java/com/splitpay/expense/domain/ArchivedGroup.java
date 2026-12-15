package com.splitpay.expense.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Table technique (pas une entite metier) : groupes archives, alimentee par l'evenement GroupArchived.
 * Sert uniquement a refuser la creation de nouvelles depenses dans un groupe archive.
 */
@Entity
@Table(name = "archived_group")
public class ArchivedGroup {

    @Id
    @Column(name = "group_id")
    private UUID groupId;

    @Column(name = "received_at", nullable = false)
    private LocalDateTime receivedAt;

    protected ArchivedGroup() {
    }

    public ArchivedGroup(UUID groupId) {
        this.groupId = groupId;
        this.receivedAt = LocalDateTime.now();
    }

    public UUID getGroupId() { return groupId; }
    public LocalDateTime getReceivedAt() { return receivedAt; }
}
