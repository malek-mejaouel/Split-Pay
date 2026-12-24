package tn.esprit.splitpay.recurring.exception;

public class ConflictOperationException extends RuntimeException {
    public ConflictOperationException(String message) {
        super(message);
    }
}
