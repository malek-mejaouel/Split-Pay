package com.splitpay.budget.client;

import com.splitpay.budget.client.dto.CurrentUserIdentityResponse;
import com.splitpay.budget.client.dto.GroupMemberResponse;
import com.splitpay.budget.client.dto.KycStatusResponse;
import com.splitpay.budget.client.dto.UserContactResponse;
import com.splitpay.budget.exception.ApiException;
import com.splitpay.budget.exception.ErrorCode;
import com.splitpay.budget.exception.ResourceNotFoundException;
import feign.FeignException;
import java.util.List;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * Fallback du {@link UserClient}.
 * <ul>
 *   <li>403 / 404 du user-service : reponses metier (pas membre, groupe inconnu),
 *       l'exception d'origine est relancee pour que {@code GroupGateway} les traduise ;</li>
 *   <li>toute autre erreur (reseau, 5xx, timeout, circuit ouvert) : valeur {@code null},
 *       traduite en 503 UPSTREAM_UNAVAILABLE : on ne confond pas "pas membre" et "panne".</li>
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
                // Une panne ne doit pas donner un 401 : le frontend fermerait la session.
                if (!(cause instanceof FeignException.Unauthorized || cause instanceof FeignException.NotFound)) {
                    throw new ApiException(ErrorCode.UPSTREAM_UNAVAILABLE,
                            "Le profil SplitPay n'a pas pu etre lu (user-service indisponible).");
                }
                return new CurrentUserIdentityResponse(null);
            }

            @Override
            public List<GroupMemberResponse> getGroupMembers(UUID groupId) {
                if (cause instanceof FeignException.Forbidden || cause instanceof FeignException.NotFound) {
                    throw (FeignException) cause;
                }
                log.warn("user-service indisponible lors de la lecture des membres du groupe {} : {}",
                        groupId, cause.getMessage());
                return null;
            }

            @Override
            public KycStatusResponse getKycStatus(UUID id) {
                // KYC inconnu : le portefeuille applique le plafond le plus bas.
                log.warn("Statut KYC de {} inconnu : {}", id, cause.getMessage());
                return new KycStatusResponse(id, null);
            }

            @Override
            public UserContactResponse getContact(UUID id) {
                if (cause instanceof FeignException.NotFound) {
                    throw new ResourceNotFoundException("This person does not have a SplitPay account.");
                }
                log.warn("user-service indisponible lors de la lecture du contact {} : {}", id, cause.getMessage());
                throw new ApiException(ErrorCode.UPSTREAM_UNAVAILABLE,
                        "The accounts service is unavailable. Please try again in a moment.");
            }
        };
    }
}
