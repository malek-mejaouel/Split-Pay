package tn.esprit.splitpay.user.dto;

import java.time.Instant;
import java.util.UUID;

public record GroupResponse(
        UUID id,
        String name,
        String description,
        UUID ownerId,
        long memberCount,
        Instant createdAt
) {
}
