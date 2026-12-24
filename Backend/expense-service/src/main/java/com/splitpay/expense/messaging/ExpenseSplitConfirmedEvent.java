package com.splitpay.expense.messaging;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Contenu ({@code data}) de l'evenement publie apres validation de la repartition (consomme par Settlement Service,
 * qui cree une dette par membre : debiteur = memberId, creancier = payerId). Routing key : expense.split.confirmed
 */
public record ExpenseSplitConfirmedEvent(
        Long expenseId,
        UUID groupId,
        UUID payerId,
        String title,
        BigDecimal totalAmount,
        String category,
        LocalDate expenseDate,
        List<Share> shares) {

    public record Share(UUID memberId, BigDecimal amountDue) {
    }
}
