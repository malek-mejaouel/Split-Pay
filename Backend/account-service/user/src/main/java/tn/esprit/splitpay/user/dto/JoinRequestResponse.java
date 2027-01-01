package tn.esprit.splitpay.user.dto;

import java.time.Instant;
import java.util.UUID;

/** A pending join request, as shown to the owner of the group. */
public record JoinRequestResponse(
        UUID groupId,
        String groupName,
        UUID userId,
        String firstName,
        String lastName,
        String email,
        Instant requestedAt
) {
}
