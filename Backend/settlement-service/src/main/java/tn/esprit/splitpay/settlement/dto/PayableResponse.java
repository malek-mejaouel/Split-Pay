package tn.esprit.splitpay.settlement.dto;

import tn.esprit.splitpay.settlement.entity.DebtStatus;

import java.math.BigDecimal;

/** Answer of the internal endpoint called by Wallet before a transfer. */
public record PayableResponse(Long debtId, Long debtorId, Long creditorId, DebtStatus status,
                              BigDecimal remainingAmount, BigDecimal pendingAmount, BigDecimal payableAmount,
                              String currency) {
}
