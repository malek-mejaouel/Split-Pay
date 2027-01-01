package tn.esprit.splitpay.settlement.dto;

import java.util.UUID;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CreateDebtRequest(
        @NotNull UUID groupId,
        @NotNull UUID debtorId,
        @NotNull @Positive @Digits(integer = 9, fraction = 3) BigDecimal originalAmount,
        @FutureOrPresent LocalDate dueDate,
        @Size(max = 255) String description,
        @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter ISO code") String currency) {
}
