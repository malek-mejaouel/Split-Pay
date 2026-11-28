package tn.esprit.splitpay.user.dto;

import tn.esprit.splitpay.user.entity.DocumentType;
import tn.esprit.splitpay.user.entity.KycRequestStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Representation of a KYC submission. Only ever returned from ADMIN-tagged
 * endpoints, which is why the document number is included: a reviewer needs it.
 * It is never logged.
 */
public record KycRequestResponse(
        UUID id,
        UUID userId,
        DocumentType documentType,
        String documentNumber,
        KycRequestStatus status,
        String rejectionReason,
        UUID reviewedBy,
        Instant reviewedAt,
        Instant createdAt
) {
}
