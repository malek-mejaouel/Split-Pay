package com.splitpay.savings.messaging;

/** Cles de routing utilisees sur l'exchange topic {@code splitpay.events}. */
public final class EventTypes {

    /** Publie par le user-service, consomme ici. */
    public static final String USER_REGISTERED = "user.registered";

    /** Publie ici, consomme par le user-service et le notification-service. */
    public static final String GOAL_REACHED = "goal.reached";

    /** Publie ici, consomme par le notification-service. */
    public static final String GOAL_CREATED = "goal.created";

    /** Publie ici, consomme par le portefeuille (budget-service) qui rembourse les contributions. */
    public static final String GOAL_CANCELLED = "goal.cancelled";

    /** Idem pour une contribution abandonnee alors que la reponse du portefeuille s'etait perdue. */
    public static final String CONTRIBUTION_CANCELLED = "contribution.cancelled";

    private EventTypes() {
    }
}
