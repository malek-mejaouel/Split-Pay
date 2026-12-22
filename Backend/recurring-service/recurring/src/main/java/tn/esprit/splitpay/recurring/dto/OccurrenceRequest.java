package tn.esprit.splitpay.recurring.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Payload de creation / modification d'une echeance (occurrence).
 * Utilise par {@code POST /api/recurring/{id}/occurrences} et
 * {@code PUT /api/recurring/occurrences/{occId}}.
 */
public record OccurrenceRequest(
        @NotNull(message = "La date d'échéance est obligatoire")
        LocalDate scheduledDate,
        @NotNull(message = "Le montant est obligatoire")
        @DecimalMin(value = "0.01", message = "Le montant doit être supérieur à zéro")
        @Digits(integer = 17, fraction = 2, message = "Le montant ne peut pas dépasser 17 chiffres entiers et 2 décimales")
        BigDecimal amount,
        @Size(max = 500, message = "Les observations ne peuvent pas dépasser 500 caractères")
        String observations
) {
}
