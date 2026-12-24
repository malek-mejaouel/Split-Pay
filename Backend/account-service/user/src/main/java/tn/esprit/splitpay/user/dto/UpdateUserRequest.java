package tn.esprit.splitpay.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * PUT /api/users/me. Email is owned by Keycloak and is intentionally not editable here.
 */
public record UpdateUserRequest(

        @NotBlank(message = "firstName is required")
        @Size(max = 100, message = "firstName must not exceed 100 characters")
        String firstName,

        @NotBlank(message = "lastName is required")
        @Size(max = 100, message = "lastName must not exceed 100 characters")
        String lastName,

        @Size(max = 30, message = "phone must not exceed 30 characters")
        String phone
) {
}
