package com.splitpay.budget.wallet.dto;

import com.splitpay.budget.wallet.entity.Direction;
import com.splitpay.budget.wallet.entity.TransactionType;
import com.splitpay.budget.wallet.entity.WalletTransaction;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TransactionResponse(
        UUID id,
        Direction direction,
        TransactionType type,
        BigDecimal amount,
        BigDecimal balanceAfter,
        String currency,
        String title,
        String note,
        UUID counterpartyId,
        String reference,
        Instant occurredAt
) {

    public static TransactionResponse of(WalletTransaction transaction) {
        return new TransactionResponse(transaction.getId(), transaction.getDirection(), transaction.getType(),
                transaction.getAmount(), transaction.getBalanceAfter(), transaction.getCurrency(),
                transaction.getTitle(), transaction.getNote(), transaction.getCounterpartyId(),
                transaction.getReference(), transaction.getCreatedAt());
    }
}
