package tn.esprit.splitpay.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tn.esprit.splitpay.user.entity.DocumentType;

/** POST /api/kyc. */
public record CreateKycRequest(

        @NotNull(message = "documentType is required")
        DocumentType documentType,

        @NotBlank(message = "documentNumber is required")
        @Size(max = 100, message = "documentNumber must not exceed 100 characters")
        String documentNumber
) {
}
