package com.splitpay.savings.service;

import com.splitpay.savings.client.UserClient;
import com.splitpay.savings.client.dto.KycStatus;
import com.splitpay.savings.client.dto.KycStatusResponse;
import com.splitpay.savings.exception.ApiException;
import com.splitpay.savings.exception.ErrorCode;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Point d'entree unique vers le user-service (appel synchrone).
 * <p>
 * Utilise par le "KYC gate" : aucune operation d'epargne n'est autorisee tant que
 * le KYC de l'utilisateur n'est pas VALIDATED. La resilience (circuit breaker +
 * retry + fallback) est portee par {@link UserClient} : un user-service en panne
 * est transforme en 503 plutot qu'en 403 (on ne doit pas confondre "pas de KYC"
 * et "service en panne").
 */
@Service
@Slf4j
public class UserGateway {

    private final UserClient userClient;
    private final boolean kycEnforcementEnabled;

    public UserGateway(UserClient userClient,
                       @Value("${savings.kyc.enforcement-enabled:true}") boolean kycEnforcementEnabled) {
        this.userClient = userClient;
        this.kycEnforcementEnabled = kycEnforcementEnabled;
    }

    /**
     * Verifie que le KYC de l'utilisateur est VALIDATED.
     *
     * @throws ApiException 403 {@code KYC_REQUIRED} si le KYC n'est pas valide,
     *                      503 {@code UPSTREAM_UNAVAILABLE} si user-service est injoignable.
     */
    public void requireValidatedKyc(UUID userId) {
        if (!kycEnforcementEnabled) {
            log.debug("KYC enforcement disabled (dev), skipping the gate for user {}", userId);
            return;
        }

        KycStatusResponse response = userClient.getKycStatus(userId);
        if (response == null || response.kycStatus() == null) {
            throw new ApiException(ErrorCode.UPSTREAM_UNAVAILABLE,
                    "Le statut KYC n'a pas pu etre verifie (user-service indisponible).");
        }
        if (response.kycStatus() != KycStatus.VALIDATED) {
            throw new ApiException(ErrorCode.KYC_REQUIRED,
                    "Le KYC de l'utilisateur doit etre VALIDATED avant toute operation d'epargne (statut actuel : "
                            + response.kycStatus() + ").");
        }
    }
}
