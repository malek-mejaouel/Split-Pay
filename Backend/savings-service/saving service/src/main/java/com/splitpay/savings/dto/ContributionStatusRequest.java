package com.splitpay.savings.dto;

import com.splitpay.savings.entity.ContributionStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(name = "ContributionStatusRequest")
public record ContributionStatusRequest(
        @NotNull(message = "Le statut est obligatoire.")
        ContributionStatus status
) {
}
