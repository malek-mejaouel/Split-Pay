package com.splitpay.budget.wallet.entity;

/** What a wallet movement is about. */
public enum TransactionType {
    /** Money added by the user (simulated external payment). */
    TOP_UP,
    /** Money sent to another member. */
    TRANSFER,
    /** Repayment of a debt (settlement-service). */
    REPAYMENT,
    /** Contribution to a savings goal (savings-service). */
    SAVINGS,
    /** Shared expense paid from the wallet (expense-service). */
    EXPENSE,
    /** Same, for an expense created from a recurring rule (recurring-service). */
    RECURRING,
    /** Money given back: expense changed or deleted, savings goal cancelled. */
    REFUND
}
