package tn.esprit.splitpay.user.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tn.esprit.splitpay.user.entity.KycRequestStatus;

/**
 * PATCH /api/kyc/{id}: an ADMIN validates or rejects a submission.
 * The reason is mandatory when rejecting (enforced by the service).
 */
public record KycReviewRequest(

        @NotNull(message = "status is required")
        KycRequestStatus status,

        @Size(max = 500, message = "rejectionReason must not exceed 500 characters")
        String rejectionReason
) {
}
