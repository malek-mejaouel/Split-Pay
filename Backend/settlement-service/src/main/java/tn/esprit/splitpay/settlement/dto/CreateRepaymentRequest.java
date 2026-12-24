package tn.esprit.splitpay.settlement.dto;

import jakarta.validation.constraints.*;
import tn.esprit.splitpay.settlement.entity.PaymentMethod;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CreateRepaymentRequest(
        @NotNull @Positive @Digits(integer = 9, fraction = 3) BigDecimal amount,
        @NotNull PaymentMethod paymentMethod,
        @NotBlank @Size(max = 64) String idempotencyKey,
        @PastOrPresent LocalDateTime paymentDate) {
}
