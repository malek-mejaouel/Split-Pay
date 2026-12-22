package com.splitpay.budget.entity;

/** Cycle de vie d'un budget. Seul un budget ACTIVE recoit des depenses. */
public enum BudgetStatus {
    ACTIVE,
    CLOSED,
    CANCELLED
}
