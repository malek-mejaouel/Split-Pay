package tn.esprit.splitpay.settlement.messaging.events;

import java.math.BigDecimal;

public record ExpenseSplitConfirmedPayload(Long expenseId, Long groupId, Long payerId, BigDecimal totalAmount,
                                           String currency) {
}
