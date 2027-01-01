package tn.esprit.splitpay.settlement.client;

import java.util.UUID;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Optional Fraud check. Disabled by default; fails open if Fraud is down (it is optional). */
@Slf4j
@Component
@RequiredArgsConstructor
public class FraudGateway {

    private final FraudClient fraudClient;

    @Value("${clients.fraud.enabled:false}")
    private boolean enabled;

    @CircuitBreaker(name = "fraud", fallbackMethod = "fraudUnavailable")
    public FraudAuthorizationResponse authorize(UUID userId) {
        if (!enabled) {
            return new FraudAuthorizationResponse(userId, true, null);
        }
        return fraudClient.authorization(userId);
    }

    private FraudAuthorizationResponse fraudUnavailable(UUID userId, Throwable t) {
        log.warn("Fraud check unavailable for user {}, allowing: {}", userId, t.toString());
        return new FraudAuthorizationResponse(userId, true, null);
    }
}
