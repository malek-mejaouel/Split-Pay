package tn.esprit.splitpay.recurring.exception;

public class DuplicateRecurringException extends RuntimeException {
    public DuplicateRecurringException() {
        super("Une récurrence active avec ce titre et cette fréquence existe déjà dans le groupe");
    }
}
