package com.splitpay.expense.mapper;

import com.splitpay.expense.domain.Expense;
import com.splitpay.expense.domain.ExpenseShare;
import com.splitpay.expense.dto.ExpenseResponse;
import com.splitpay.expense.dto.ShareResponse;

import java.math.BigDecimal;
import java.util.List;

public final class ExpenseMapper {

    private ExpenseMapper() {
    }

    public static ShareResponse toShareResponse(ExpenseShare s) {
        return new ShareResponse(s.getId(), s.getMemberId(), s.getAmountDue(), s.getPercentage(), s.getDescription());
    }

    public static ExpenseResponse toResponse(Expense e) {
        List<ShareResponse> shares = e.getShares().stream().map(ExpenseMapper::toShareResponse).toList();
        BigDecimal allocated = e.getShares().stream()
                .map(ExpenseShare::getAmountDue)
                .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
        return new ExpenseResponse(
                e.getId(), e.getGroupId(), e.getPayerId(), e.getTitle(), e.getDescription(),
                e.getAmount(), e.getCategory(), e.getExpenseDate(), e.getSplitType(), e.getStatus(),
                e.getRecurringId(), e.getOccurrenceId(), e.isPaidFromWallet(), e.getCreatedAt(), e.getConfirmedAt(),
                allocated, e.getAmount().subtract(allocated), shares, null);
    }
}
