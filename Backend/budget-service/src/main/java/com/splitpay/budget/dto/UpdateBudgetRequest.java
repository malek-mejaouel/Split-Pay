package com.splitpay.budget.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Modification des informations generales d'un budget (le groupe ne change jamais). */
public record UpdateBudgetRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull @DecimalMin(value = "0.01", message = "le montant total doit etre superieur a 0")
        @DecimalMax("999999999999999.99")
        @Digits(integer = 15, fraction = 2) BigDecimal totalAmount,
        @NotNull LocalDate startDate,
        @NotNull LocalDate endDate,
        @Min(1) @Max(100) Integer alertThresholdPercent
) {
}
