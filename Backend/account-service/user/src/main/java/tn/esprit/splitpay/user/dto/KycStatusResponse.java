package tn.esprit.splitpay.user.dto;

import tn.esprit.splitpay.user.entity.KycStatus;

import java.util.UUID;

/** Lightweight alternative used by other services to gate money operations. */
public record KycStatusResponse(
        UUID userId,
        KycStatus kycStatus
) {
}
