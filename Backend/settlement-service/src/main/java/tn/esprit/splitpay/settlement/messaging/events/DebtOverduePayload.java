package tn.esprit.splitpay.settlement.messaging.events;

import java.util.UUID;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DebtOverduePayload(Long debtId, UUID groupId, UUID debtorId, UUID creditorId,
                                 BigDecimal remainingAmount, LocalDate dueDate) {
}
