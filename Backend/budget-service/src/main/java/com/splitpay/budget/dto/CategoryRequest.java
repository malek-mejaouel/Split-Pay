package com.splitpay.budget.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Creation ou modification d'une categorie budgetaire (nom, plafond, description). */
public record CategoryRequest(
        @NotBlank @Size(max = 100) String categoryName,
        @NotNull @DecimalMin(value = "0.01", message = "le plafond doit etre superieur a 0")
        @DecimalMax("999999999999999.99")
        @Digits(integer = 15, fraction = 2) BigDecimal allocatedAmount,
        @Size(max = 255) String description
) {
}
