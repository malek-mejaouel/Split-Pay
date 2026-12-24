package tn.esprit.splitpay.settlement.dto;

import java.util.UUID;

import tn.esprit.splitpay.settlement.entity.PaymentMethod;
import tn.esprit.splitpay.settlement.entity.RepaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RepaymentResponse(
        Long id,
        Long debtId,
        UUID payerId,
        BigDecimal amount,
        LocalDateTime paymentDate,
        PaymentMethod paymentMethod,
        String transactionId,
        RepaymentStatus status,
        String failureReason,
        String idempotencyKey,
        LocalDateTime createdAt) {
}
