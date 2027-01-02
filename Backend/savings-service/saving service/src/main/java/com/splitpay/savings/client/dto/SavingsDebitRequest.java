package com.splitpay.savings.client.dto;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Prelevement d'une contribution sur le portefeuille de l'utilisateur connecte. L'id de la contribution
 * sert de cle d'idempotence : un nouvel essai ne preleve jamais deux fois.
 */
public record SavingsDebitRequest(UUID contributionId, UUID goalId, String goalName, BigDecimal amount) {
}
