package com.splitpay.savings.dto;

import com.splitpay.savings.entity.GoalStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Schema(name = "GoalResponse", description = "Objectif d'epargne")
public record GoalResponse(
        UUID id,
        UUID userId,
        String name,
        String description,
        BigDecimal targetAmount,
        BigDecimal currentAmount,
        LocalDate deadline,
        GoalStatus status,
        LocalDateTime createdAt
) {
}
