package com.splitpay.expense.strategy;

import java.math.BigDecimal;
import java.util.UUID;

/** Resultat d'une strategie : la part calculee d'un membre. */
public record ShareAllocation(UUID memberId, BigDecimal amountDue, BigDecimal percentage, String description) {
}
