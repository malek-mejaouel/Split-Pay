package com.splitpay.expense.dto;

import java.math.BigDecimal;

/** Budget de la categorie juste avant l'enregistrement de la depense. */
public record BudgetCheck(BigDecimal allocatedAmount, BigDecimal availableAmount, boolean withinCeiling) {
}
