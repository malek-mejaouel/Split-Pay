package com.splitpay.budget.dto;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Reponse de l'appel synchrone expense-service -> budget-service : montant encore
 * disponible dans une categorie avant de valider une nouvelle depense.
 * <p>
 * {@code budgetDefined = false} (aucun budget actif ou categorie inconnue) n'est pas
 * une erreur : l'appelant decide s'il accepte la depense sans suivi budgetaire.
 */
public record AvailabilityResponse(
        UUID groupId,
        String category,
        boolean budgetDefined,
        UUID budgetId,
        BigDecimal allocatedAmount,
        BigDecimal spentAmount,
        BigDecimal availableAmount,
        /** Vrai si {@code amount} (parametre optionnel) tient dans le montant disponible. */
        Boolean withinCeiling
) {
    public static AvailabilityResponse undefined(UUID groupId, String category) {
        return new AvailabilityResponse(groupId, category, false, null, null, null, null, null);
    }
}
