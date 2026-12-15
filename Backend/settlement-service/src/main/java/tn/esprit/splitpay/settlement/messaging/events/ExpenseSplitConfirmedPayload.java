package tn.esprit.splitpay.settlement.messaging.events;

import java.util.UUID;

import java.math.BigDecimal;

public record ExpenseSplitConfirmedPayload(String expenseId, UUID groupId, UUID payerId, BigDecimal totalAmount,
                                           String currency) {
}
