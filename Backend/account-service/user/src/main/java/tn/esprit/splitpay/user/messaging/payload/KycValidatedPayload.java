package tn.esprit.splitpay.user.messaging.payload;

import java.util.UUID;

/** Data of a {@code kyc.validated} event. */
public record KycValidatedPayload(
        UUID userId,
        UUID kycRequestId
) {
}
