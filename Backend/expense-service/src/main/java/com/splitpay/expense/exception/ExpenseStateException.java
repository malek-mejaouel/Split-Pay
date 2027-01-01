package com.splitpay.expense.exception;

/** Operation impossible dans l'etat actuel (depense confirmee, groupe archive...) -> HTTP 409. */
public class ExpenseStateException extends RuntimeException {
    public ExpenseStateException(String message) {
        super(message);
    }
}
