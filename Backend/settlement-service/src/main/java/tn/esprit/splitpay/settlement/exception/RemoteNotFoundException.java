package tn.esprit.splitpay.settlement.exception;

/** Remote service answered 404. */
public class RemoteNotFoundException extends RuntimeException {
    public RemoteNotFoundException(String message) {
        super(message);
    }
}
