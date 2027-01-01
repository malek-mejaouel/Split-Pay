package tn.esprit.splitpay.settlement.dto;

import java.util.UUID;

import tn.esprit.splitpay.settlement.entity.DebtStatus;

import java.math.BigDecimal;

/** Answer of the internal endpoint called by Wallet before a transfer. */
public record PayableResponse(Long debtId, UUID debtorId, UUID creditorId, DebtStatus status,
                              BigDecimal remainingAmount, BigDecimal pendingAmount, BigDecimal payableAmount,
                              String currency) {
}
