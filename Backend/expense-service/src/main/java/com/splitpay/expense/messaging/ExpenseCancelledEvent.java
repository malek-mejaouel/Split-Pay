package com.splitpay.expense.messaging;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Contenu ({@code data}) de l'evenement publie a la suppression d'une depense. Routing key : expense.cancelled.
 * Budget retire {@code amount} du cumul de la categorie ; le portefeuille rembourse le payeur s'il avait ete debite.
 */
public record ExpenseCancelledEvent(
        Long expenseId,
        UUID groupId,
        BigDecimal amount,
        String category,
        LocalDate expenseDate,
        String title) {
}
