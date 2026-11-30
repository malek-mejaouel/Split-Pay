package com.splitpay.savings.dto;

import com.splitpay.savings.validation.NoHtml;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Schema(name = "ContributionCreateRequest", description = "Enregistrement d'une contribution")
public record ContributionCreateRequest(
        @NotNull(message = "Le montant de la contribution est obligatoire.")
        @DecimalMin(value = "0.01", message = "Le montant doit etre strictement positif.")
        @Digits(integer = 17, fraction = 2, message = "Le montant doit comporter au maximum 2 decimales.")
        BigDecimal amount,

        @PastOrPresent(message = "La date de contribution ne peut pas etre dans le futur.")
        LocalDate contributionDate,

        @Schema(description = "Identifiant externe de transaction Wallet, facultatif")
        UUID transactionId,

        @Size(max = 1000, message = "La description ne peut pas depasser 1000 caracteres.")
        @NoHtml
        String description
) {
}
