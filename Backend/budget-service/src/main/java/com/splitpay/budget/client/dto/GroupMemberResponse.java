package com.splitpay.budget.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.UUID;

/** Sous-ensemble de la reponse du user-service pour GET /api/groups/{id}/members. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GroupMemberResponse(UUID userId, String role, String status) {
}
