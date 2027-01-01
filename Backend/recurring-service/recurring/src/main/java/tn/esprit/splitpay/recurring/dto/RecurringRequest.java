package tn.esprit.splitpay.recurring.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tn.esprit.splitpay.recurring.enums.Frequency;
import tn.esprit.splitpay.recurring.enums.SplitType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record RecurringRequest(
        @NotBlank(message = "Le titre est obligatoire")
        @Size(min = 3, max = 100, message = "Le titre doit contenir entre 3 et 100 caractères")
        String title,
        @Size(max = 255, message = "La description ne peut pas dépasser 255 caractères")
        String description,
        @NotNull(message = "Le montant est obligatoire")
        @DecimalMin(value = "0.01", message = "Le montant doit être supérieur à zéro")
        @Digits(integer = 17, fraction = 2, message = "Le montant ne peut pas dépasser 17 chiffres entiers et 2 décimales")
        BigDecimal amount,
        @Pattern(regexp = "^[A-Z]{3}$", message = "La devise doit contenir exactement trois lettres majuscules")
        String currency,
        @NotNull(message = "Le type de partage est obligatoire")
        SplitType splitType,
        @NotNull(message = "La fréquence est obligatoire")
        Frequency frequency,
        @NotNull(message = "La prochaine échéance est obligatoire")
        @FutureOrPresent(message = "La prochaine échéance doit être aujourd'hui ou dans le futur")
        LocalDate nextDueDate,
        @NotNull(message = "L'identifiant du groupe est obligatoire")
        UUID groupId
) {
}
