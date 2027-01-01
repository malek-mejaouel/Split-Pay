package tn.esprit.splitpay.settlement.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/** All fields optional; null = unchanged. originalAmount only on a manual debt (rule 5). */
public record UpdateDebtRequest(
        @FutureOrPresent LocalDate dueDate,
        @Size(max = 255) String description,
        @Positive @Digits(integer = 9, fraction = 3) BigDecimal originalAmount) {
}
