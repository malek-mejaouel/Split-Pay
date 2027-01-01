package tn.esprit.splitpay.settlement.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Offset two opposite debts of the same group: debtA (A owes B) against debtB (B owes A).
 * idempotencyKey is optional; send one so a double click never compensates twice.
 */
public record CompensationRequest(
        @NotNull Long debtA,
        @NotNull Long debtB,
        @Size(max = 60) String idempotencyKey) {
}
