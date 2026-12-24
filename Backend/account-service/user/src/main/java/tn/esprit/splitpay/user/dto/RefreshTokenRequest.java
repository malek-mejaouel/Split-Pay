package tn.esprit.splitpay.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** POST /api/auth/refresh and POST /api/auth/logout body: the refresh token. */
public record RefreshTokenRequest(

        @NotBlank(message = "refreshToken is required")
        @Size(max = 4096, message = "refreshToken is too long")
        String refreshToken
) {
}
