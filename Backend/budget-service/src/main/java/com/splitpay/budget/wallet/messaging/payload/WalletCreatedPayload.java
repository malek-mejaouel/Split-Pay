package com.splitpay.budget.wallet.messaging.payload;

import java.util.UUID;

/** Data of {@code wallet.created}, consumed by account-service. */
public record WalletCreatedPayload(UUID userId, UUID walletId, String currency) {
}
