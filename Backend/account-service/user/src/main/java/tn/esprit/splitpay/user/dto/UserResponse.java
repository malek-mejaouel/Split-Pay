package tn.esprit.splitpay.user.dto;

import tn.esprit.splitpay.user.entity.KycStatus;
import tn.esprit.splitpay.user.entity.UserStatus;

import java.time.Instant;
import java.util.UUID;

/** Public profile of a user. Never carries the Keycloak id. */
public record UserResponse(
        UUID id,
        String email,
        String firstName,
        String lastName,
        String phone,
        UserStatus status,
        KycStatus kycStatus,
        Instant createdAt,
        Instant updatedAt
) {
}
