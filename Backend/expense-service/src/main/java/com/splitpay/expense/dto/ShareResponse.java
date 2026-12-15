package com.splitpay.expense.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record ShareResponse(Long id, UUID memberId, BigDecimal amountDue, BigDecimal percentage, String description) {
}
