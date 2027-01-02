package com.splitpay.budget.wallet.dto;

import java.util.UUID;

/** Internal: the transfer is confirmed by a {@code wallet.transfer.completed} event. */
public record RepaymentTransferResponse(UUID transactionId, String status) {
}
