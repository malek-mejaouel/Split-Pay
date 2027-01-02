package com.splitpay.budget.wallet.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

/** Internal: debt repayment requested by settlement-service. */
public record RepaymentTransferRequest(
        @NotNull(message = "is required") UUID fromUserId,
        @NotNull(message = "is required") UUID toUserId,
        @NotNull(message = "is required")
        @DecimalMin(value = "0.001", message = "must be greater than 0")
        @Digits(integer = 12, fraction = 3, message = "has too many digits") BigDecimal amount,
        String currency,
        @NotBlank(message = "is required") @Size(max = 100, message = "is too long") String reference,
        @NotBlank(message = "is required") @Size(max = 80, message = "is too long") String idempotencyKey
) {
}
