package tn.esprit.splitpay.settlement.dto;

import java.math.BigDecimal;

/** Result of a compensation: the amount offset, both debts after it, and the two COMPENSATION repayments. */
public record CompensationResponse(BigDecimal amount, String currency,
                                   DebtResponse debtA, DebtResponse debtB,
                                   RepaymentResponse repaymentA, RepaymentResponse repaymentB) {
}
