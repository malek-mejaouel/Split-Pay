package tn.esprit.splitpay.settlement.exception;

/** Remote service answered 5xx. */
public class RemoteServiceException extends RuntimeException {
    public RemoteServiceException(String message) {
        super(message);
    }
}
