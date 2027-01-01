package tn.esprit.splitpay.settlement.exception;

/** 404: debt or repayment not found. */
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
