package tn.esprit.splitpay.settlement.client;

import java.math.BigDecimal;

/** Body of POST /api/wallets/transfers. reference = "REPAYMENT-" + repaymentId. */
public record TransferRequest(Long fromUserId, Long toUserId, BigDecimal amount, String currency,
                              String reference, String idempotencyKey) {
}
