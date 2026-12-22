package com.splitpay.budget.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CurrentUserIdentityResponse(UUID id) {
}
