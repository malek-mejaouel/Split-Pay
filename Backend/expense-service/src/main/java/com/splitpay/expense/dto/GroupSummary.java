package com.splitpay.expense.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record GroupSummary(UUID groupId, long expenseCount, BigDecimal totalAmount, BigDecimal averageAmount) {
}
