package com.splitpay.budget.dto;

import com.splitpay.budget.entity.BudgetCategory;
import java.math.BigDecimal;
import java.util.UUID;

/** Une categorie avec son plafond, le cumul depense et l'ecart restant. */
public record CategoryResponse(
        UUID id,
        UUID budgetId,
        String categoryName,
        String description,
        BigDecimal allocatedAmount,
        BigDecimal spentAmount,
        BigDecimal remainingAmount,
        BigDecimal usagePercent,
        boolean overBudget
) {
    public static CategoryResponse from(BudgetCategory c) {
        return new CategoryResponse(
                c.getId(),
                c.getBudget().getId(),
                c.getCategoryName(),
                c.getDescription(),
                c.getAllocatedAmount(),
                c.getSpentAmount(),
                c.remaining(),
                c.usagePercent(),
                c.isOverBudget());
    }
}
