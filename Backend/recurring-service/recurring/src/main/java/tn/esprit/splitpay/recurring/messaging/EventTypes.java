package tn.esprit.splitpay.recurring.messaging;

/** Cles de routing utilisees sur l'exchange topic {@code splitpay.events}. */
public final class EventTypes {

    /** Publie ici, consomme par le notification-service (une echeance arrive). */
    public static final String RECURRING_OCCURRENCE_READY = "recurring.occurrence.ready";

    /** Publie par le expense-service, consomme ici. */
    public static final String EXPENSE_CREATED = "expense.created";

    private EventTypes() {
    }
}
