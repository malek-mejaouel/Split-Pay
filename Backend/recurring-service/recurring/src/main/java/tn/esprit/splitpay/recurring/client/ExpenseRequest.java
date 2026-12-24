package tn.esprit.splitpay.recurring.client;

import tn.esprit.splitpay.recurring.enums.SplitType;

import java.math.BigDecimal;
import java.util.UUID;

public record ExpenseRequest(
        UUID groupId,
        UUID payerId,
        BigDecimal amount,
        SplitType splitType,
        UUID recurringId,
        UUID occurrenceId
) {
}
