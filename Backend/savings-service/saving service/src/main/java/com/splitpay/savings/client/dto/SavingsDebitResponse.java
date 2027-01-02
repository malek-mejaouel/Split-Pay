package com.splitpay.savings.client.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record SavingsDebitResponse(UUID transactionId, BigDecimal newBalance) {
}
