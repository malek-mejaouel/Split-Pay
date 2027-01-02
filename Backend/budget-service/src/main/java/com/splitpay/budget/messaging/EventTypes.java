package com.splitpay.budget.messaging;

/** Cles de routing utilisees sur l'exchange topic {@code splitpay.events}. */
public final class EventTypes {

    /** Publie par l'expense-service, consomme ici. */
    public static final String EXPENSE_CREATED = "expense.created";

    /** Publie par l'expense-service (montant, categorie ou date modifies), consomme ici. */
    public static final String EXPENSE_UPDATED = "expense.updated";
    /** Publie par l'expense-service, consomme ici. */
    public static final String EXPENSE_CANCELLED = "expense.cancelled";

    /** Publie ici, consomme par le notification-service. */
    public static final String BUDGET_THRESHOLD_REACHED = "budget.threshold-reached";

    private EventTypes() {
    }
}
