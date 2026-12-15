package com.splitpay.expense.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/** Ajout ou modification manuelle de la part d'un membre. */
public record ShareRequest(
        @NotNull(message = "memberId est obligatoire") UUID memberId,
        @NotNull(message = "amountDue est obligatoire")
        @DecimalMin(value = "0.01", message = "amountDue doit etre superieur a 0")
        @Digits(integer = 10, fraction = 2, message = "amountDue : 2 decimales maximum") BigDecimal amountDue,
        @DecimalMin(value = "0.01", message = "percentage doit etre superieur a 0")
        @DecimalMax(value = "100.00", message = "percentage ne peut pas depasser 100")
        @Digits(integer = 3, fraction = 2, message = "percentage : 2 decimales maximum") BigDecimal percentage,
        @Size(max = 255, message = "description : 255 caracteres maximum") String description) {
}
