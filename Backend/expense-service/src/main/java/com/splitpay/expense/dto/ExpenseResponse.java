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
        boolean paidFromWallet,
        LocalDateTime createdAt,
        LocalDateTime confirmedAt,
        BigDecimal allocatedAmount,
        BigDecimal remainingAmount,
        List<ShareResponse> shares,
        /** Renseigne uniquement a la creation, si un budget du groupe couvre la depense. */
        BudgetCheck budgetCheck) {

    public ExpenseResponse withBudgetCheck(BudgetCheck check) {
        return new ExpenseResponse(id, groupId, payerId, title, description, amount, category, expenseDate, splitType,
                status, recurringId, occurrenceId, paidFromWallet, createdAt, confirmedAt, allocatedAmount, remainingAmount, shares,
                check);
    }
}
