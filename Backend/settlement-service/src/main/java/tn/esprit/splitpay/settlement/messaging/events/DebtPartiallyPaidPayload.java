package tn.esprit.splitpay.settlement.messaging.events;

import java.math.BigDecimal;

public record DebtPartiallyPaidPayload(Long debtId, Long groupId, Long debtorId, Long creditorId,
                                       BigDecimal amountPaid, BigDecimal remainingAmount) {
}
