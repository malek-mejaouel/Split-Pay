package com.splitpay.budget.dto;

import com.splitpay.budget.entity.BudgetStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateStatusRequest(@NotNull BudgetStatus status) {
}
