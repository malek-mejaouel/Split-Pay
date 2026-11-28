package tn.esprit.splitpay.user.client;

import java.math.BigDecimal;
import java.util.UUID;

/** What wallet-service returns on GET /api/wallets/by-user/{userId}. */
public record WalletResponse(
        UUID id,
        UUID userId,
        BigDecimal balance,
        String currency
) {
}
