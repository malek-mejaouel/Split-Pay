package tn.esprit.splitpay.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** POST /api/groups/{id}/members - add an existing SplitPay user by id or email. */
public record AddGroupMemberRequest(

        UUID userId,

        @Email(message = "email must be valid")
        @Size(max = 255, message = "email must not exceed 255 characters")
        String email
) {
    @AssertTrue(message = "provide either userId or email")
    public boolean hasTarget() {
        return (userId != null) != (email != null && !email.isBlank());
    }
}
