package com.splitpay.savings.client;

import com.splitpay.savings.client.dto.KycStatusResponse;
import com.splitpay.savings.client.dto.CurrentUserIdentityResponse;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Client OpenFeign vers le user-service. Le nom est resolu via Eureka
 * ({@code user-service}) et l'identite de l'appelant est relayee par
 * {@link FeignJwtRelayInterceptor} (profil par defaut) ou
 * {@link FeignDevHeaderInterceptor} (profil dev).
 * <p>
 * Protege par Resilience4j (circuit breaker + retry) comme {@link WalletClient} :
 * un user-service indisponible fait basculer vers {@link UserClientFallbackFactory}
 * au lieu de propager l'erreur reseau.
 */
@FeignClient(name = "user-service", path = "/api/users", fallbackFactory = UserClientFallbackFactory.class)
public interface UserClient {

    /** Resolves the Keycloak subject to the durable SplitPay profile UUID. */
    @GetMapping("/me")
    @CircuitBreaker(name = "userService")
    @Retry(name = "userService")
    CurrentUserIdentityResponse getCurrentUser();

    /** Contrat interne utilise pour verifier le KYC avant une operation d'epargne. */
    @GetMapping("/{id}/kyc-status")
    @CircuitBreaker(name = "userService")
    @Retry(name = "userService")
    KycStatusResponse getKycStatus(@PathVariable("id") UUID id);
}
