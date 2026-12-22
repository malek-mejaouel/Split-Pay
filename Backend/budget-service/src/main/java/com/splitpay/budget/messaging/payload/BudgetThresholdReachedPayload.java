package com.splitpay.budget.messaging.payload;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Contenu de {@code budget.threshold-reached} : une categorie vient d'atteindre
 * son seuil d'alerte. {@code userId} designe le createur du budget (destinataire
 * de la notification).
 */
public record BudgetThresholdReachedPayload(
        UUID budgetId,
        UUID groupId,
        UUID userId,
        String budgetName,
        String categoryName,
        BigDecimal allocatedAmount,
        BigDecimal spentAmount,
        BigDecimal usagePercent,
        int thresholdPercent
) {
}
