package tn.esprit.splitpay.user.messaging.payload;

import java.util.UUID;

/**
 * Data of a {@code kyc.rejected} event.
 * The reason is free text typed by an ADMIN: it is never logged here.
 */
public record KycRejectedPayload(
        UUID userId,
        UUID kycRequestId,
        String reason
) {
}
