package com.splitpay.savings.messaging.payload;

import java.util.List;
import java.util.UUID;

/**
 * Donnees de {@code goal.cancelled} et {@code contribution.cancelled}. Le portefeuille rembourse, une seule
 * fois, celles de ces contributions qu'il a reellement prelevees.
 */
public record ContributionsCancelledPayload(UUID userId, UUID goalId, List<UUID> contributionIds) {
}
