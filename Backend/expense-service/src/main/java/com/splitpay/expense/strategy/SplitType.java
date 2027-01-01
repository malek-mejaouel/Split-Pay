package com.splitpay.expense.strategy;

/** Methode de repartition d'une depense. */
public enum SplitType {
    /** Parts egales (EqualSplitStrategy). */
    EQUAL,
    /** Repartition par pourcentage (PercentageSplitStrategy). */
    PERCENTAGE,
    /** Montants personnalises saisis par l'utilisateur (CustomSplitStrategy). */
    EXACT
}
