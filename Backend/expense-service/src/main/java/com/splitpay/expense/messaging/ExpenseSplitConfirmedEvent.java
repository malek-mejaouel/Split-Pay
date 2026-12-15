package com.splitpay.expense.messaging;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Evenement metier publie apres validation de la repartition (consomme par Settlement Service,
 * qui cree une dette par membre : debiteur = memberId, creancier = payerId). Routing key : expense.split.confirmed
 */
public record ExpenseSplitConfirmedEvent(
        String eventId,
        String eventType,
        LocalDateTime occurredAt,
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
