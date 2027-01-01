package com.splitpay.expense.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;
import java.util.UUID;

/**
 * Appel synchrone Expense -> Account Service (OpenFeign + Eureka, nom Eureka : user-service).
 *
 *   GET /api/groups/{groupId}/members  ->  200 [{ "userId": "...", "firstName": "...", ... }]  (membres actifs)
 *                                      ->  403 si l'utilisateur connecte n'est pas membre du groupe
 *                                      ->  404 si le groupe n'existe pas
 *
 * L'identite de l'utilisateur est relayee par {@link UserIdentityRelayInterceptor}.
 */
@FeignClient(name = "${app.group-service.name:user-service}", path = "${app.group-service.path:}")
public interface GroupClient {

    @GetMapping("/api/groups/{groupId}/members")
    List<GroupMember> getMembers(@PathVariable("groupId") UUID groupId);

    /** Seul userId est utile ici : les autres champs de la reponse sont ignores. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record GroupMember(UUID userId) {
    }
}
