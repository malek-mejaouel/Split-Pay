package tn.esprit.splitpay.settlement.client;

import java.util.UUID;

import java.math.BigDecimal;

/** Body of POST /api/wallets/transfers. reference = "REPAYMENT-" + repaymentId. */
public record TransferRequest(UUID fromUserId, UUID toUserId, BigDecimal amount, String currency,
                              String reference, String idempotencyKey) {
}
