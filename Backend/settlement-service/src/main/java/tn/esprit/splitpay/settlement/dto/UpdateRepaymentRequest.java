package tn.esprit.splitpay.settlement.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Modify a PENDING cash repayment. Null = unchanged. */
public record UpdateRepaymentRequest(
        @Positive @Digits(integer = 9, fraction = 3) BigDecimal amount,
        @PastOrPresent LocalDateTime paymentDate) {
}
