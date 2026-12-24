package com.splitpay.expense.strategy;

import java.math.BigDecimal;
import java.util.UUID;

/** Donnee d'entree d'une strategie : un participant et, selon la methode, son pourcentage ou son montant. */
public record ParticipantInput(UUID memberId, BigDecimal percentage, BigDecimal amount, String description) {
}
