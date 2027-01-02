package com.splitpay.budget.wallet.dto;

import java.math.BigDecimal;
import java.util.UUID;

/** {@code moneyIn}, {@code moneyOut} and {@code monthlyDelta} cover the current month. */
public record WalletSummaryResponse(
        UUID walletId,
        BigDecimal balance,
        String currency,
        BigDecimal moneyIn,
        BigDecimal moneyOut,
        BigDecimal monthlyDelta,
        long transactionCount
) {
}
