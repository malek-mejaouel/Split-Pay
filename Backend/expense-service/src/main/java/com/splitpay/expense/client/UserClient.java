package com.splitpay.expense.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.UUID;

/**
 * Identite de l'utilisateur connecte (Account Service). {@code contextId} distinct : {@link GroupClient}
 * vise le meme service.
 */
@FeignClient(name = "${app.group-service.name:user-service}", contextId = "expenseUserClient",
        path = "${app.group-service.path:}")
public interface UserClient {

    @GetMapping("/api/users/me")
    CurrentUser getCurrentUser();

    /** Seul l'id est utile ici. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record CurrentUser(UUID id) {
    }
}
