package tn.esprit.splitpay.settlement.exception;

/** 400: business validation failed (e.g. debtor = creditor). */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
        super(message);
    }
}
