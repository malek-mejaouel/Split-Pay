package tn.esprit.splitpay.settlement.client;

/** Wallet's answer: status = ACCEPTED; the final result arrives later as an event. */
public record TransferResponse(String transactionId, String status) {
}
