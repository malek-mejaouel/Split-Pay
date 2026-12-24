package tn.esprit.splitpay.recurring.exception;

public class RecurringNotFoundException extends RuntimeException {
    public RecurringNotFoundException() {
        super("La récurrence demandée est introuvable");
    }
}
