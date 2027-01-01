package tn.esprit.splitpay.settlement.dto;

import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;
import tn.esprit.splitpay.settlement.entity.DebtStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record DebtResponse(
        Long id,
        UUID groupId,
        String expenseId,
        UUID creditorId,
        UUID debtorId,
        BigDecimal originalAmount,
        BigDecimal remainingAmount,
        BigDecimal payableAmount,
        String currency,
        String description,
        LocalDate dueDate,
        DebtStatus status,
        LocalDateTime createdAt,
        LocalDateTime settledAt,
        List<RepaymentResponse> repayments) {
}
