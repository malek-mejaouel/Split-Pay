package tn.esprit.splitpay.user.dto;

import jakarta.validation.constraints.NotNull;
import tn.esprit.splitpay.user.entity.UserStatus;

public record AdminUserStatusRequest(
        @NotNull UserStatus status
) {
}
