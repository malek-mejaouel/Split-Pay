package tn.esprit.splitpay.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * POST /api/users/me/password. Both passwords are forwarded to Keycloak and never
 * persisted or logged. The new one follows the same policy as {@link RegisterRequest}.
 */
public record ChangePasswordRequest(

        @NotBlank(message = "current password is required")
        @Size(max = 200, message = "must not exceed 200 characters")
        String currentPassword,

        @NotBlank(message = "new password is required")
        @Size(min = 8, max = 200, message = "password must be between 8 and 200 characters")
        String newPassword
) {
}
