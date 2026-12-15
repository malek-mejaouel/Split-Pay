package tn.esprit.splitpay.settlement.messaging.events;

import java.util.UUID;

import java.math.BigDecimal;

public record DebtPartiallyPaidPayload(Long debtId, UUID groupId, UUID debtorId, UUID creditorId,
                                       BigDecimal amountPaid, BigDecimal remainingAmount) {
}
