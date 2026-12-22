package tn.esprit.splitpay.settlement.messaging.events;

import java.math.BigDecimal;
import java.time.Instant;

/** Payload of WalletTransferCompleted (completedAt) and WalletTransferFailed (reason). */
public record WalletTransferPayload(String transactionId, String reference, BigDecimal amount, Instant completedAt,
                                    String reason) {
}
