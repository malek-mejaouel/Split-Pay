package com.splitpay.expense.dto;

import com.splitpay.expense.domain.ExpenseStatus;
import com.splitpay.expense.strategy.SplitType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record ExpenseResponse(
        Long id,
        UUID groupId,
        UUID payerId,
        String title,
        String description,
        BigDecimal amount,
        String category,
        LocalDate expenseDate,
        SplitType splitType,
        ExpenseStatus status,
        UUID recurringId,
        UUID occurrenceId,
        LocalDateTime createdAt,
        LocalDateTime confirmedAt,
        BigDecimal allocatedAmount,
        BigDecimal remainingAmount,
        List<ShareResponse> shares) {
}
