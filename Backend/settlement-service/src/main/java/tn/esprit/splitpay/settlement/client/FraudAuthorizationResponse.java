package tn.esprit.splitpay.settlement.client;

public record FraudAuthorizationResponse(Long userId, boolean authorized, String reason) {
}
