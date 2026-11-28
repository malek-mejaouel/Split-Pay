package tn.esprit.splitpay.user.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** POST /api/groups/{id}/members - the owner adds an existing SplitPay user. */
public record AddGroupMemberRequest(

        @NotNull(message = "userId is required")
        UUID userId
) {
}
