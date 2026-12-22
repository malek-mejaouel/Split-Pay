package com.splitpay.budget.service;

import com.splitpay.budget.client.UserClient;
import com.splitpay.budget.client.dto.GroupMemberResponse;
import com.splitpay.budget.exception.ApiException;
import com.splitpay.budget.exception.ErrorCode;
import com.splitpay.budget.exception.ResourceNotFoundException;
import feign.FeignException;
import java.util.List;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Point d'entree unique vers le user-service (appel synchrone sortant) : verifie
 * qu'un utilisateur est membre du groupe auquel un budget se rattache.
 * <p>
 * La resilience (circuit breaker + retry + fallback) est portee par {@link UserClient}.
 * Une panne du user-service donne un 503 et non un 403 : "pas membre" et "service
 * en panne" ne doivent jamais etre confondus.
 */
@Service
@Slf4j
public class GroupGateway {

    private final UserClient userClient;
    private final boolean enforcementEnabled;

    public GroupGateway(UserClient userClient,
                        @Value("${budget.membership.enforcement-enabled:true}") boolean enforcementEnabled) {
        this.userClient = userClient;
        this.enforcementEnabled = enforcementEnabled;
    }

    /**
     * @throws ApiException 403 {@code NOT_GROUP_MEMBER}, 404 si le groupe est inconnu,
     *                      503 {@code UPSTREAM_UNAVAILABLE} si user-service est injoignable.
     */
    public void requireMember(UUID groupId, UUID userId) {
        if (!enforcementEnabled) {
            log.debug("Membership enforcement disabled (dev), skipping the check for group {}", groupId);
            return;
        }

        List<GroupMemberResponse> members;
        try {
            members = userClient.getGroupMembers(groupId);
        } catch (FeignException.NotFound ex) {
            throw new ResourceNotFoundException("Groupe introuvable.");
        } catch (FeignException.Forbidden ex) {
            throw new ApiException(ErrorCode.NOT_GROUP_MEMBER, "Vous n'etes pas membre de ce groupe.");
        }

        if (members == null) {
            throw new ApiException(ErrorCode.UPSTREAM_UNAVAILABLE,
                    "L'appartenance au groupe n'a pas pu etre verifiee (user-service indisponible).");
        }
        boolean member = members.stream().anyMatch(m -> userId.equals(m.userId()));
        if (!member) {
            throw new ApiException(ErrorCode.NOT_GROUP_MEMBER, "Vous n'etes pas membre de ce groupe.");
        }
    }
}
