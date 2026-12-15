package com.splitpay.savings.client;

import com.splitpay.savings.client.dto.KycStatus;
import com.splitpay.savings.client.dto.KycStatusResponse;
import com.splitpay.savings.client.dto.CurrentUserIdentityResponse;
import feign.FeignException;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * Fallback du {@link UserClient} : traite les deux cas differemment.
 * <ul>
 *   <li>404 (aucun profil SplitPay pour cet id) : ce n'est pas une panne, la
 *       reponse porte le statut NONE, ce qui se traduit par un 403 KYC_REQUIRED ;</li>
 *   <li>toute autre erreur (reseau, 5xx, timeout) : statut null, ce qui se
 *       traduit par un 503 UPSTREAM_UNAVAILABLE cote {@code UserGateway}.</li>
 * </ul>
 */
@Component
@Slf4j
public class UserClientFallbackFactory implements FallbackFactory<UserClient> {

    @Override
    public UserClient create(Throwable cause) {
        return new UserClient() {
            @Override
            public CurrentUserIdentityResponse getCurrentUser() {
                log.warn("Impossible de resoudre le profil SplitPay courant : {}", cause.getMessage());
                return new CurrentUserIdentityResponse(null);
            }

            @Override
            public KycStatusResponse getKycStatus(UUID id) {
                if (cause instanceof FeignException.NotFound) {
                    return new KycStatusResponse(id, KycStatus.NONE);
                }
                log.warn("user-service indisponible lors de la verification KYC de {} : {}", id, cause.getMessage());
                return new KycStatusResponse(id, null);
            }
        };
    }
}
