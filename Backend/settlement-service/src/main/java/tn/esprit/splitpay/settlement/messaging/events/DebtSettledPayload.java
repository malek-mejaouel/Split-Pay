package tn.esprit.splitpay.settlement.messaging.events;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record DebtSettledPayload(Long debtId, Long groupId, Long debtorId, Long creditorId,
                                 BigDecimal originalAmount, LocalDateTime settledAt) {
}
