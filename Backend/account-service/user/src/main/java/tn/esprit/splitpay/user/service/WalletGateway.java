package tn.esprit.splitpay.user.service;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.stereotype.Service;
import tn.esprit.splitpay.user.client.WalletClient;
import tn.esprit.splitpay.user.client.WalletResponse;
import tn.esprit.splitpay.user.config.ResilienceConfig;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/**
 * Single entry point to the wallet-service balance.
 * <p>
 * Always degrades instead of throwing: an empty Optional means "could not be
 * determined", which each caller turns into the appropriate response (a null
 * balance on GET /api/users/me, or a 503 when deleting an account).
 */
@Service
public class WalletGateway {

    private static final Logger log = LoggerFactory.getLogger(WalletGateway.class);

    private final WalletClient walletClient;
    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;
    private final boolean stubEnabled;

    public WalletGateway(WalletClient walletClient,
                         CircuitBreakerFactory<?, ?> circuitBreakerFactory,
                         @Value("${splitpay.wallet.stub:false}") boolean stubEnabled) {
        this.walletClient = walletClient;
        this.circuitBreakerFactory = circuitBreakerFactory;
        this.stubEnabled = stubEnabled;
    }

    /** @return the balance, or empty when the wallet service is unreachable. */
    public Optional<BigDecimal> balanceOf(UUID userId) {
        if (stubEnabled) {
            log.debug("Wallet stub is enabled, reporting a zero balance for {}", userId);
            return Optional.of(BigDecimal.ZERO);
        }

        CircuitBreaker circuitBreaker = circuitBreakerFactory.create(ResilienceConfig.WALLET_CIRCUIT_BREAKER);
        try {
            WalletResponse wallet = circuitBreaker.run(
                    () -> walletClient.getWalletByUser(userId),
                    throwable -> {
                        log.warn("Wallet service call failed for user {}: {}", userId, throwable.getMessage());
                        return null;
                    });
            if (wallet == null) {
                return Optional.empty();
            }
            return Optional.of(wallet.balance() == null ? BigDecimal.ZERO : wallet.balance());
        } catch (FeignException.NotFound ex) {
            // No wallet yet is a legitimate answer, not an outage.
            return Optional.of(BigDecimal.ZERO);
        } catch (Exception ex) {
            log.warn("Wallet service unavailable for user {}: {}", userId, ex.getMessage());
            return Optional.empty();
        }
    }
}
