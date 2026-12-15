package tn.esprit.splitpay.settlement.exception;

/** 401: no caller identity (X-User-Id header / JWT). */
public class UnauthorizedException extends RuntimeException {
    public UnauthorizedException(String message) {
        super(message);
    }
}
