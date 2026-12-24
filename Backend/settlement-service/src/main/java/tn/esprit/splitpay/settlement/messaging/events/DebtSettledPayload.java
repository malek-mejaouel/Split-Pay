package tn.esprit.splitpay.settlement.messaging.events;

import java.util.UUID;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record DebtSettledPayload(Long debtId, UUID groupId, UUID debtorId, UUID creditorId,
                                 BigDecimal originalAmount, LocalDateTime settledAt) {
}
