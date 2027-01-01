package tn.esprit.splitpay.recurring.dto;

import jakarta.validation.constraints.NotNull;

public record ActiveRequest(
        @NotNull(message = "Le statut actif est obligatoire")
        Boolean active
) {
}
