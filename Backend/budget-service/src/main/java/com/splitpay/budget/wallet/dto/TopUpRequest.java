package com.splitpay.budget.wallet.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record TopUpRequest(
        @NotNull(message = "is required")
        @DecimalMin(value = "1", message = "must be at least 1")
        @Digits(integer = 9, fraction = 3, message = "has too many digits") BigDecimal amount
) {
}
