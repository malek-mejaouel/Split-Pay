package tn.esprit.splitpay.settlement.exception;

/** 409: amount greater than the payable amount. */
public class AmountExceedsPayableException extends RuntimeException {
    public AmountExceedsPayableException(String message) {
        super(message);
    }
}
