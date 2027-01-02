package com.splitpay.budget.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.UUID;

/** {@code kycStatus}: NONE, PENDING, VALIDATED or REJECTED; null when user-service could not answer. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record KycStatusResponse(UUID userId, String kycStatus) {

    public boolean validated() {
        return "VALIDATED".equals(kycStatus);
    }
}
