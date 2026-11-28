package tn.esprit.splitpay.user.messaging.payload;

import java.util.UUID;

/** Data of a {@code group.member-added} event. */
public record GroupMemberAddedPayload(
        UUID groupId,
        UUID userId,
        UUID addedBy
) {
}
