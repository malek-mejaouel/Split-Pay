package tn.esprit.splitpay.settlement.messaging.events;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DebtOverduePayload(Long debtId, Long groupId, Long debtorId, Long creditorId,
                                 BigDecimal remainingAmount, LocalDate dueDate) {
}
