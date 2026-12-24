package com.splitpay.expense.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Participant a une repartition : selon splitType de la depense,
 * EQUAL -> memberId seul ; PERCENTAGE -> memberId + percentage ; EXACT -> memberId + amount.
 */
public record SplitParticipant(
        @NotNull(message = "memberId est obligatoire") UUID memberId,
        @Digits(integer = 3, fraction = 2, message = "percentage : 2 decimales maximum") BigDecimal percentage,
        @Digits(integer = 10, fraction = 2, message = "amount : 2 decimales maximum") BigDecimal amount,
        @Size(max = 255, message = "description : 255 caracteres maximum") String description) {
}
