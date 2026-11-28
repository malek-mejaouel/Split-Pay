package tn.esprit.splitpay.user.dto;

import tn.esprit.splitpay.user.entity.MemberRole;
import tn.esprit.splitpay.user.entity.MemberStatus;

import java.time.Instant;
import java.util.UUID;

/** A member of a group, enriched with the profile data clients need to render it. */
public record GroupMemberResponse(
        UUID userId,
        String firstName,
        String lastName,
        String email,
        MemberRole role,
        MemberStatus status,
        Instant joinedAt
) {
}
