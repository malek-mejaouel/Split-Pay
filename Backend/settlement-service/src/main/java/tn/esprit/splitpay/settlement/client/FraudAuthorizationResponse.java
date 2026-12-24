package tn.esprit.splitpay.settlement.client;

import java.util.UUID;

public record FraudAuthorizationResponse(UUID userId, boolean authorized, String reason) {
}
