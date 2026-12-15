package tn.esprit.splitpay.settlement.dto;

import tn.esprit.splitpay.settlement.entity.PaymentMethod;
import tn.esprit.splitpay.settlement.entity.RepaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RepaymentResponse(
        Long id,
        Long debtId,
        Long payerId,
        BigDecimal amount,
        LocalDateTime paymentDate,
        PaymentMethod paymentMethod,
        String transactionId,
        RepaymentStatus status,
        String failureReason,
        String idempotencyKey,
        LocalDateTime createdAt) {
}
