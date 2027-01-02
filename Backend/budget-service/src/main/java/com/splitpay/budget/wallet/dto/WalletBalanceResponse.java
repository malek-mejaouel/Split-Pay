package com.splitpay.budget.wallet.dto;

import com.splitpay.budget.wallet.entity.Wallet;
import java.math.BigDecimal;
import java.util.UUID;

/** Internal: read by account-service. */
public record WalletBalanceResponse(UUID id, UUID userId, BigDecimal balance, String currency) {

    public static WalletBalanceResponse of(Wallet wallet) {
        return new WalletBalanceResponse(wallet.getId(), wallet.getUserId(), wallet.getBalance(),
                wallet.getCurrency());
    }
}
