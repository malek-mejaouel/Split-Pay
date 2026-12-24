package tn.esprit.splitpay.settlement.messaging.events;

import tn.esprit.splitpay.settlement.client.ExpenseDto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** {@code title} and {@code shares} are optional: without shares they are fetched from Expense. */
public record ExpenseSplitConfirmedPayload(String expenseId, UUID groupId, UUID payerId, BigDecimal totalAmount,
                                           String currency, String title, List<ExpenseDto.ShareDto> shares) {
}
