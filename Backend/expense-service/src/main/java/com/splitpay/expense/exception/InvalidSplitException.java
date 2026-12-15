package com.splitpay.expense.exception;

/** Repartition invalide (montants, pourcentages, membres...) -> HTTP 422. */
public class InvalidSplitException extends RuntimeException {
    public InvalidSplitException(String message) {
        super(message);
    }
}
