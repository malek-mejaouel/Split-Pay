package tn.esprit.splitpay.recurring.exception;

public class ForbiddenOperationException extends RuntimeException {
    public ForbiddenOperationException() {
        super("Vous n'êtes pas autorisé à modifier cette récurrence");
    }
}
