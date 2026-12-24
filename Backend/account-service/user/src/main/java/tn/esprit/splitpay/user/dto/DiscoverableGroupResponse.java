package tn.esprit.splitpay.user.dto;

import java.util.UUID;

/** A group the caller is not a member of: only its name is public. */
public record DiscoverableGroupResponse(
        UUID id,
        String name,
        boolean requested
) {
}
