package tn.esprit.splitpay.settlement.exception;

/** Wallet did not answer in time: outcome unknown, the Wallet event decides. */
public class WalletTimeoutException extends RuntimeException {
    public WalletTimeoutException(String message) {
        super(message);
    }
}
