package tn.esprit.splitpay.settlement.exception;

/** 409: wrong state for the requested action. */
public class InvalidStateException extends RuntimeException {
    public InvalidStateException(String message) {
        super(message);
    }
}
