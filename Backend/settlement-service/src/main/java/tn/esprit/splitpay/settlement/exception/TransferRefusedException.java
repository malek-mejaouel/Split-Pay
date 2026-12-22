package tn.esprit.splitpay.settlement.exception;

import lombok.Getter;

/** 422: Wallet refused the transfer (insufficient funds, wallet blocked...). */
@Getter
public class TransferRefusedException extends RuntimeException {
    private final String reason;

    public TransferRefusedException(String reason) {
        super("Wallet refused the transfer: " + reason);
        this.reason = reason;
    }
}
