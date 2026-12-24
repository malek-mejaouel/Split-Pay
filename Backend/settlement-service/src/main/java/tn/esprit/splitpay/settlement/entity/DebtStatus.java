package tn.esprit.splitpay.settlement.entity;

public enum DebtStatus {
    PENDING, PARTIALLY_PAID, SETTLED, OVERDUE, CANCELLED;

    /** SETTLED and CANCELLED are final (rule 7). */
    public boolean isFinal() {
        return this == SETTLED || this == CANCELLED;
    }

    /** States in which money is still owed. */
    public boolean isOpen() {
        return this == PENDING || this == PARTIALLY_PAID || this == OVERDUE;
    }
}
