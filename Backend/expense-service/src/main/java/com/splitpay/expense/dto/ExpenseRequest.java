package com.splitpay.expense.dto;

import com.splitpay.expense.strategy.SplitType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record ExpenseRequest(
        @NotNull(message = "groupId est obligatoire") UUID groupId,
        @NotNull(message = "payerId est obligatoire") UUID payerId,
        @NotBlank(message = "title est obligatoire") @Size(max = 150, message = "title : 150 caracteres maximum") String title,
        @Size(max = 500, message = "description : 500 caracteres maximum") String description,
        @NotNull(message = "amount est obligatoire")
        @DecimalMin(value = "0.01", message = "amount doit etre superieur a 0")
        @Digits(integer = 10, fraction = 2, message = "amount : 10 chiffres et 2 decimales maximum") BigDecimal amount,
        @NotBlank(message = "category est obligatoire") @Size(max = 60, message = "category : 60 caracteres maximum") String category,
        @NotNull(message = "expenseDate est obligatoire (format yyyy-MM-dd)") LocalDate expenseDate,
        @NotNull(message = "splitType est obligatoire (EQUAL, PERCENTAGE ou EXACT)") SplitType splitType,
        UUID recurringId,
        UUID occurrenceId,
        /** Debiter le portefeuille du payeur. Absent : false a la creation, inchange a la modification. */
        Boolean paidFromWallet) {
}
