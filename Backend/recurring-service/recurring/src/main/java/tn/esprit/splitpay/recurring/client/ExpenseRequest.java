package tn.esprit.splitpay.recurring.client;

import tn.esprit.splitpay.recurring.entity.RecurringExpense;
import tn.esprit.splitpay.recurring.entity.RecurringOccurrence;
import tn.esprit.splitpay.recurring.enums.SplitType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Corps de {@code POST /api/expenses}, tel que le valide le expense-service. */
public record ExpenseRequest(
        UUID groupId,
        UUID payerId,
        String title,
        String description,
        BigDecimal amount,
        String category,
        LocalDate expenseDate,
        String splitType,
        UUID recurringId,
        UUID occurrenceId,
        boolean paidFromWallet
) {
    /** Une règle récurrente n'a pas de catégorie : ses dépenses sont regroupées sous celle-ci. */
    static final String CATEGORY = "recurring";

    public static ExpenseRequest from(RecurringExpense recurring, RecurringOccurrence occurrence) {
        return from(recurring, occurrence, false);
    }

    /** {@code paidFromWallet} : débiter le portefeuille du payeur, qui est l'utilisateur connecté. */
    public static ExpenseRequest from(RecurringExpense recurring, RecurringOccurrence occurrence,
                                      boolean paidFromWallet) {
        return new ExpenseRequest(
                recurring.getGroupId(),
                recurring.getPayerId(),
                recurring.getTitle(),
                recurring.getDescription(),
                occurrence.getAmount() != null ? occurrence.getAmount() : recurring.getAmount(),
                CATEGORY,
                occurrence.getScheduledDate(),
                // Le expense-service nomme PERCENTAGE ce que ce service nomme PERCENT.
                recurring.getSplitType() == SplitType.PERCENT ? "PERCENTAGE" : recurring.getSplitType().name(),
                recurring.getId(),
                occurrence.getId(),
                paidFromWallet);
    }
}
