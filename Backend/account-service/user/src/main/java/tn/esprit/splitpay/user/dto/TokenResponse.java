package tn.esprit.splitpay.user.dto;

/**
 * Response of the /api/auth endpoints: the Keycloak-signed tokens the browser
 * keeps and sends back as {@code Authorization: Bearer ...}.
 *
 * <p>{@code idToken} may be null when the requested scope does not include
 * {@code openid}.
 */
public record TokenResponse(
        String accessToken,
        String refreshToken,
        String idToken,
        long expiresIn,
        String tokenType
) {
}
