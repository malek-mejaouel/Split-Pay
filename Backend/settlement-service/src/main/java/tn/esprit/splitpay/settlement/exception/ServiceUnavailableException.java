package tn.esprit.splitpay.settlement.exception;

/** 503: remote service unavailable (connection refused, circuit open). */
public class ServiceUnavailableException extends RuntimeException {
    public ServiceUnavailableException(String message) {
        super(message);
    }
}
