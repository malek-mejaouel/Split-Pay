package tn.esprit.splitpay.settlement.dto;

import java.util.UUID;

import java.math.BigDecimal;

/** A member's position in a group: net = owed to me - I owe. */
public record BalanceResponse(UUID groupId, UUID userId, BigDecimal totalIOwe, BigDecimal totalOwedToMe,
                              BigDecimal net) {
}
