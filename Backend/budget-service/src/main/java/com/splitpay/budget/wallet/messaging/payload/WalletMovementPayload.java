package com.splitpay.budget.wallet.messaging.payload;

import com.splitpay.budget.wallet.entity.TransactionType;
import com.splitpay.budget.wallet.entity.WalletTransaction;
import java.math.BigDecimal;
import java.util.UUID;

/** Data of {@code wallet.credited} and {@code wallet.debited}, consumed by notification-service. */
public record WalletMovementPayload(
        UUID transactionId,
        UUID walletId,
        UUID userId,
        TransactionType type,
        BigDecimal amount,
        String currency,
        BigDecimal balanceAfter,
        String title,
        UUID counterpartyId,
        String reference
) {

    public static WalletMovementPayload of(WalletTransaction transaction) {
        return new WalletMovementPayload(transaction.getId(), transaction.getWalletId(), transaction.getUserId(),
                transaction.getType(), transaction.getAmount(), transaction.getCurrency(),
                transaction.getBalanceAfter(), transaction.getTitle(), transaction.getCounterpartyId(),
                transaction.getReference());
    }
}
