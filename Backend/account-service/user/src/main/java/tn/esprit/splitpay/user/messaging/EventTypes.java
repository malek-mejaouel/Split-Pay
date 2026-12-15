package tn.esprit.splitpay.user.messaging;

/** Routing keys used on the {@code splitpay.events} topic exchange. */
public final class EventTypes {

    public static final String USER_REGISTERED = "user.registered";
    public static final String KYC_VALIDATED = "kyc.validated";
    public static final String KYC_REJECTED = "kyc.rejected";
    public static final String GROUP_MEMBER_ADDED = "group.member-added";
    public static final String GROUP_CREATED = "group.created";

    /** Consumed, not published. */
    public static final String WALLET_CREATED = "wallet.created";
    public static final String GOAL_REACHED = "goal.reached";

    private EventTypes() {
    }
}
