package com.splitpay.expense.messaging;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Contenu ({@code data}) de l'evenement publie quand le montant, la categorie, la date ou le paiement par portefeuille d'une depense change.
 * Routing key : expense.updated. Budget remplace l'ancien montant par le nouveau ;
 * le portefeuille ajuste ce que {@code payerId} a paye.
 */
public record ExpenseUpdatedEvent(
        Long expenseId,
        UUID groupId,
        BigDecimal amount,
        String category,
        LocalDate expenseDate,
        BigDecimal previousAmount,
        String previousCategory,
        LocalDate previousExpenseDate,
        UUID payerId,
        String title,
        UUID recurringId,
        boolean paidFromWallet) {
}
