package com.splitpay.budget.wallet.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

/** Internal: savings-service takes a contribution from the wallet of the signed-in user. */
public record SavingsDebitRequest(
        @NotNull(message = "is required") UUID contributionId,
        @NotNull(message = "is required") UUID goalId,
        @Size(max = 200, message = "is too long") String goalName,
        @NotNull(message = "is required")
        @DecimalMin(value = "0.01", message = "must be greater than 0")
        @Digits(integer = 12, fraction = 3, message = "has too many digits") BigDecimal amount
) {
}
