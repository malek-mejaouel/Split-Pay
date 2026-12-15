package tn.esprit.splitpay.user.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * Keycloak settings used by the backend-mediated login flow.
 *
 * <p>The browser never talks to Keycloak: it posts its credentials to
 * {@code /api/auth/login} and this service exchanges them with the realm's
 * token endpoint (Direct Access Grant) using a <em>confidential</em> client.
 * The client secret therefore never leaves the server.
 */
@ConfigurationProperties(prefix = "splitpay.auth")
public record AuthProperties(
        String realmIssuerUri,
        String adminApiUrl,
        String clientId,
        String clientSecret,
        String scope
) {

    /** {@code {realm}/protocol/openid-connect/token}. */
    public String tokenEndpoint() {
        return trimTrailingSlash(realmIssuerUri) + "/protocol/openid-connect/token";
    }

    /** {@code {realm}/protocol/openid-connect/revoke}. */
    public String revokeEndpoint() {
        return trimTrailingSlash(realmIssuerUri) + "/protocol/openid-connect/revoke";
    }

    /** {@code {adminApiUrl}/users} of the Keycloak Admin REST API. */
    public String usersEndpoint() {
        return trimTrailingSlash(adminApiUrl) + "/users";
    }

    /** True when every value needed to reach Keycloak is present. */
    public boolean configured() {
        return StringUtils.hasText(realmIssuerUri)
                && StringUtils.hasText(clientId)
                && StringUtils.hasText(clientSecret);
    }

    private static String trimTrailingSlash(String value) {
        String trimmed = value == null ? "" : value.trim();
        int end = trimmed.length();
        while (end > 0 && trimmed.charAt(end - 1) == '/') {
            end--;
        }
        return trimmed.substring(0, end);
    }
}
