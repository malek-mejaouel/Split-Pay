package tn.esprit.splitpay.user.messaging.payload;

import java.util.UUID;

/** Data of a {@code user.registered} event. */
public record UserRegisteredPayload(
        UUID userId,
        String email,
        String firstName,
        String lastName
) {
}
