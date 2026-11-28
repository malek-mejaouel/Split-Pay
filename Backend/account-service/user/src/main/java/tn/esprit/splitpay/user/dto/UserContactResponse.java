package tn.esprit.splitpay.user.dto;

import java.util.UUID;

/** Internal endpoint: the minimal contact data other services need to notify a user. */
public record UserContactResponse(
        UUID id,
        String firstName,
        String lastName,
        String email,
        String phone
) {
}
