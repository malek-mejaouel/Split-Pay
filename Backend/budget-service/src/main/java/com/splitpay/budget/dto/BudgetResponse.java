package com.splitpay.budget.dto;

import com.splitpay.budget.entity.Budget;
import com.splitpay.budget.entity.BudgetStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Budget avec ses categories et les totaux calcules (alloue, depense, non alloue). */
public record BudgetResponse(
        UUID id,
        UUID groupId,
        UUID createdBy,
        String name,
        BigDecimal totalAmount,
        BigDecimal allocatedAmount,
        BigDecimal unallocatedAmount,
        BigDecimal spentAmount,
        LocalDate startDate,
        LocalDate endDate,
        BudgetStatus status,
        int alertThresholdPercent,
        Instant createdAt,
        List<CategoryResponse> categories
) {
    public static BudgetResponse from(Budget b) {
        BigDecimal allocated = b.allocatedTotal();
        return new BudgetResponse(
                b.getId(),
                b.getGroupId(),
                b.getCreatedBy(),
                b.getName(),
                b.getTotalAmount(),
                allocated,
                b.getTotalAmount().subtract(allocated),
                b.spentTotal(),
                b.getStartDate(),
                b.getEndDate(),
                b.getStatus(),
                b.getAlertThresholdPercent(),
                b.getCreatedAt(),
                b.getCategories().stream().map(CategoryResponse::from).toList());
    }
}
