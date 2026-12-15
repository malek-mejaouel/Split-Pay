package tn.esprit.splitpay.user.messaging.payload;

import java.util.UUID;

/** Data of the {@code wallet.created} event published by wallet-service. */
public record WalletCreatedPayload(
        UUID userId,
        UUID walletId,
        String currency
) {
}
