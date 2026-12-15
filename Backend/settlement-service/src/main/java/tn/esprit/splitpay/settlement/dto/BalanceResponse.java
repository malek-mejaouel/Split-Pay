package tn.esprit.splitpay.settlement.dto;

import java.math.BigDecimal;

/** A member's position in a group: net = owed to me - I owe. */
public record BalanceResponse(Long groupId, Long userId, BigDecimal totalIOwe, BigDecimal totalOwedToMe,
                              BigDecimal net) {
}
