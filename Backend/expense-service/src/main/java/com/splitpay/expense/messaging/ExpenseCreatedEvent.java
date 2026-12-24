package com.splitpay.expense.messaging;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Contenu ({@code data}) de l'evenement publie a la creation d'une depense. Routing key : expense.created.
 * Recurring marque l'echeance {@code occurrenceId} comme creee ; les deux derniers champs sont nuls
 * pour une depense saisie a la main.
 */
public record ExpenseCreatedEvent(
        Long expenseId,
        UUID groupId,
        UUID payerId,
        String title,
        BigDecimal amount,
        String category,
        LocalDate expenseDate,
        UUID recurringId,
        UUID occurrenceId) {
}
