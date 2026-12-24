package com.splitpay.savings.client.dto;

/**
 * Etat KYC d'un utilisateur, tel que renvoye par le user-service
 * ({@code GET /api/users/{id}/kyc-status}).
 */
public enum KycStatus {
    NONE,
    PENDING,
    VALIDATED,
    REJECTED
}
