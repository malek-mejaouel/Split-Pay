package tn.esprit.splitpay.user.messaging.payload;

import java.util.UUID;

/**
 * Payload of a {@code group.created} event.
 * Carries the owner name so consumers (e.g. the notification service) can build
 * a human-readable message without a round-trip to the account service.
 */
public record GroupCreatedPayload(
        UUID groupId,
        String name,
        UUID ownerId,
        String ownerName
) {
}
