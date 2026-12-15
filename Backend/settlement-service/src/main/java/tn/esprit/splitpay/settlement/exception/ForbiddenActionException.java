package tn.esprit.splitpay.settlement.exception;

/** 403: caller is not the debtor/creditor allowed for this action. */
public class ForbiddenActionException extends RuntimeException {
    public ForbiddenActionException(String message) {
        super(message);
    }
}
