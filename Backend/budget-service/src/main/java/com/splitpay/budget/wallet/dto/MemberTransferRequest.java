package com.splitpay.budget.wallet.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

/** Money sent by the signed-in user to another member. */
public record MemberTransferRequest(
        @NotNull(message = "is required") UUID toUserId,
        @NotNull(message = "is required")
        @DecimalMin(value = "0.001", message = "must be greater than 0")
        @Digits(integer = 9, fraction = 3, message = "has too many digits") BigDecimal amount,
        @Size(max = 255, message = "is limited to 255 characters") String note
) {
}
