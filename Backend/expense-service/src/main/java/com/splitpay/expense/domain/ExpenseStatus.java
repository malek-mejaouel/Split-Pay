package com.splitpay.expense.domain;

public enum ExpenseStatus {
    /** Depense creee, repartition absente ou en cours de modification. */
    DRAFT,
    /** Parts generees, en attente de validation par l'utilisateur. */
    SPLIT_GENERATED,
    /** Repartition validee : la depense n'est plus modifiable et l'evenement ExpenseSplitConfirmed est publie. */
    CONFIRMED
}
