package com.splitpay.budget.wallet.messaging;

import java.util.List;

/** Routing keys used by the wallet. */
public final class WalletEventTypes {

    // ---- consumed from splitpay.events
    public static final String USER_REGISTERED = "user.registered";
    public static final String EXPENSE_CREATED = "expense.created";
    public static final String EXPENSE_UPDATED = "expense.updated";
    public static final String EXPENSE_CANCELLED = "expense.cancelled";
    public static final String GOAL_CANCELLED = "goal.cancelled";
    public static final String CONTRIBUTION_CANCELLED = "contribution.cancelled";

    public static final List<String> CONSUMED = List.of(
            USER_REGISTERED, EXPENSE_CREATED, EXPENSE_UPDATED, EXPENSE_CANCELLED, GOAL_CANCELLED,
            CONTRIBUTION_CANCELLED);

    // ---- published on splitpay.events
    public static final String WALLET_CREATED = "wallet.created";
    public static final String WALLET_CREDITED = "wallet.credited";
    public static final String WALLET_DEBITED = "wallet.debited";
    /** An expense was marked "paid from my wallet" but the balance was too low: nothing was taken. */
    public static final String WALLET_PAYMENT_FAILED = "wallet.payment-failed";

    // ---- published on wallet.exchange, for settlement-service
    public static final String TRANSFER_COMPLETED = "wallet.transfer.completed";
    public static final String TRANSFER_FAILED = "wallet.transfer.failed";

    private WalletEventTypes() {
    }
}
