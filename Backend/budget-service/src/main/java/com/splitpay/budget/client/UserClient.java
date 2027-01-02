package com.splitpay.budget.client;

import com.splitpay.budget.client.dto.CurrentUserIdentityResponse;
import com.splitpay.budget.client.dto.GroupMemberResponse;
import com.splitpay.budget.client.dto.KycStatusResponse;
import com.splitpay.budget.client.dto.UserContactResponse;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import java.util.List;
import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Client OpenFeign vers le user-service (Account/Group Service). Le nom est resolu
 * via Eureka ({@code user-service}) et l'identite de l'appelant est relayee par
 * {@link FeignJwtRelayInterceptor} (profil par defaut) ou
 * {@link FeignDevHeaderInterceptor} (profil dev).
 */
@FeignClient(name = "user-service", path = "/api", fallbackFactory = UserClientFallbackFactory.class)
public interface UserClient {

    /** Resout le sujet Keycloak vers l'UUID du profil SplitPay. */
    @GetMapping("/users/me")
    @CircuitBreaker(name = "userService")
    @Retry(name = "userService")
    CurrentUserIdentityResponse getCurrentUser();

    /**
     * Membres actifs d'un groupe. Le user-service repond 403 si l'appelant n'en est
     * pas membre et 404 si le groupe n'existe pas.
     */
    @GetMapping("/groups/{groupId}/members")
    @CircuitBreaker(name = "userService")
    @Retry(name = "userService")
    List<GroupMemberResponse> getGroupMembers(@PathVariable("groupId") UUID groupId);

    /** Portefeuille : le plafond de recharge depend du KYC. */
    @GetMapping("/users/{id}/kyc-status")
    @CircuitBreaker(name = "userService")
    @Retry(name = "userService")
    KycStatusResponse getKycStatus(@PathVariable("id") UUID id);

    /** Portefeuille : nom d'un membre ; 404 si personne n'a cet identifiant. */
    @GetMapping("/users/{id}/contact")
    @CircuitBreaker(name = "userService")
    @Retry(name = "userService")
    UserContactResponse getContact(@PathVariable("id") UUID id);
}
