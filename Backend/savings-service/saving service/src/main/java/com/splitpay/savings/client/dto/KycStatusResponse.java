package com.splitpay.savings.client.dto;

import java.util.UUID;

/**
 * Reponse du user-service : statut KYC d'un utilisateur.
 */
public record KycStatusResponse(
        UUID userId,
        KycStatus kycStatus
) {
}
