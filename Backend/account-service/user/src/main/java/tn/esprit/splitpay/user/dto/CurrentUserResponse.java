package tn.esprit.splitpay.user.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * GET /api/users/me. {@code walletBalance} is null when the wallet service is
 * unreachable: the profile is still returned, only the balance degrades.
 */
public record CurrentUserResponse(
        UUID id,
        String email,
        String firstName,
        String lastName,
        String phone,
        String status,
        String kycStatus,
        Instant createdAt,
        Instant updatedAt,
        BigDecimal walletBalance,
        boolean admin
) {
}
