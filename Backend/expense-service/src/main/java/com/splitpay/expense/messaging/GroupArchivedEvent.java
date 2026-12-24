package com.splitpay.expense.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

/** Evenement publie par Group Service quand un groupe est archive. Seul groupId est utilise ici. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GroupArchivedEvent(UUID groupId) {
}
