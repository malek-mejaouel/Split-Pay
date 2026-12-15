package com.splitpay.savings.dto;

import com.splitpay.savings.entity.ContributionStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Schema(name = "ContributionResponse", description = "Contribution rattachee a un objectif")
public record ContributionResponse(
        UUID id,
        UUID goalId,
        BigDecimal amount,
        LocalDate contributionDate,
        UUID transactionId,
        String description,
        ContributionStatus status
) {
}
