package tn.esprit.splitpay.settlement.dto;

import tn.esprit.splitpay.settlement.entity.Debt;
import tn.esprit.splitpay.settlement.entity.Repayment;

import java.math.BigDecimal;
import java.util.List;

/** Entities never leave the service layer: controllers only see these DTOs. */
public final class DebtMapper {

    private DebtMapper() {
    }

    public static DebtResponse toResponse(Debt d, BigDecimal payable, List<Repayment> repayments) {
        return new DebtResponse(d.getId(), d.getGroupId(), d.getExpenseId(), d.getCreditorId(), d.getDebtorId(),
                d.getOriginalAmount(), d.getRemainingAmount(), payable, d.getCurrency(), d.getDescription(),
                d.getDueDate(), d.getStatus(), d.getCreatedAt(), d.getSettledAt(),
                repayments == null ? null : repayments.stream().map(DebtMapper::toResponse).toList());
    }

    public static RepaymentResponse toResponse(Repayment r) {
        return new RepaymentResponse(r.getId(), r.getDebt().getId(), r.getPayerId(), r.getAmount(),
                r.getPaymentDate(), r.getPaymentMethod(), r.getTransactionId(), r.getStatus(),
                r.getFailureReason(), r.getIdempotencyKey(), r.getCreatedAt());
    }
}
