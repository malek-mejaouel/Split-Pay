package tn.esprit.splitpay.user.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tn.esprit.splitpay.user.dto.TokenResponse;
import tn.esprit.splitpay.user.exception.BadRequestException;
import tn.esprit.splitpay.user.exception.ConflictException;
import tn.esprit.splitpay.user.exception.ServiceUnavailableException;
import tn.esprit.splitpay.user.exception.UnauthorizedException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Exchanges credentials with Keycloak on the user's behalf, so the Angular app
 * keeps its own login page and never talks to the identity provider directly.
 *
 * <ul>
 *   <li>login / refresh / logout use the <em>Direct Access Grant</em> (password)
 *       and refresh grants of a confidential client;</li>
 *   <li>registration uses the Admin REST API of the same confidential client's
 *       service account.</li>
 * </ul>
 *
 * The client secret stays on the server. Passwords and tokens are never logged.
 */
@Service
public class KeycloakAuthService {

    private static final Logger log = LoggerFactory.getLogger(KeycloakAuthService.class);
    private static final ParameterizedTypeReference<Map<String, Object>> JSON_OBJECT =
            new ParameterizedTypeReference<>() {
            };

    private final RestClient client;
    private final AuthProperties properties;

    public KeycloakAuthService(RestClient.Builder restClientBuilder, AuthProperties properties) {
        this.client = restClientBuilder.build();
        this.properties = properties;
    }

    /** Validates the credentials against Keycloak and returns the signed tokens. */
    public TokenResponse login(String username, String password) {
        requireConfigured();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "password");
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        form.add("username", username.trim());
        form.add("password", password);
        if (StringUtils.hasText(properties.scope())) {
            form.add("scope", properties.scope());
        }
        return requestTokens(form, "Invalid email or password");
    }

    /** Rotates an access token using its refresh token. */
    public TokenResponse refresh(String refreshToken) {
        requireConfigured();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "refresh_token");
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        form.add("refresh_token", refreshToken);
        return requestTokens(form, "The session has expired, sign in again");
    }

    /** Best-effort revocation of the refresh token; failures never block logout. */
    public void logout(String refreshToken) {
        if (!properties.configured() || !StringUtils.hasText(refreshToken)) {
            return;
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        form.add("token", refreshToken);
        try {
            client.post()
                    .uri(properties.revokeEndpoint())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RuntimeException ex) {
            log.debug("Keycloak token revocation failed (ignored)");
        }
    }

    /**
     * Creates the realm user through the Admin REST API (with a non-temporary
     * password and a verified email) so the profile can be linked right after.
     * The caller then opens a session with {@link #login(String, String)}.
     */
    public void provisionUser(String email, String password, String firstName, String lastName) {
        requireConfigured();
        Map<String, Object> representation = new LinkedHashMap<>();
        representation.put("username", email.trim());
        representation.put("email", email.trim());
        representation.put("firstName", firstName);
        representation.put("lastName", lastName);
        representation.put("enabled", true);
        representation.put("emailVerified", true);
        representation.put("credentials", List.of(Map.of(
                "type", "password",
                "value", password,
                "temporary", false)));

        String adminToken = serviceAccountToken();
        try {
            client.post()
                    .uri(properties.usersEndpoint())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(representation)
                    .retrieve()
                    .onStatus(status -> status.value() == 409,
                            (request, response) -> {
                                throw new ConflictException("This email is already registered");
                            })
                    .onStatus(HttpStatusCode::is4xxClientError,
                            (request, response) -> {
                                throw new BadRequestException(
                                        "The password or email does not meet the realm's policy");
                            })
                    .onStatus(HttpStatusCode::is5xxServerError,
                            (request, response) -> {
                                throw new ServiceUnavailableException(
                                        "The identity provider could not create the account");
                            })
                    .toBodilessEntity();
        } catch (ResourceAccessException ex) {
            throw new ServiceUnavailableException("The identity provider is unreachable");
        }
    }

    /**
     * Replaces the password of a signed-in user, after checking the current one.
     * A wrong current password is a 400, not a 401: the caller's session is still valid.
     *
     * @param keycloakId the "sub" of the caller's own token, never a client-supplied id
     */
    public void changePassword(String keycloakId, String email, String currentPassword, String newPassword) {
        requireConfigured();
        if (currentPassword.equals(newPassword)) {
            throw new BadRequestException("The new password must be different from the current one");
        }

        TokenResponse check;
        try {
            check = login(email, currentPassword);
        } catch (UnauthorizedException ex) {
            throw new BadRequestException("Your current password is incorrect");
        }
        // That login was only a check: do not leave its session open.
        logout(check.refreshToken());

        String adminToken = serviceAccountToken();
        try {
            client.put()
                    .uri(properties.usersEndpoint() + "/{id}/reset-password", keycloakId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("type", "password", "value", newPassword, "temporary", false))
                    .retrieve()
                    .onStatus(status -> status.value() == 400,
                            (request, response) -> {
                                throw new BadRequestException(
                                        "The new password does not meet the password policy");
                            })
                    .onStatus(HttpStatusCode::isError,
                            (request, response) -> {
                                throw new ServiceUnavailableException(
                                        "The identity provider could not change the password");
                            })
                    .toBodilessEntity();
        } catch (ResourceAccessException ex) {
            throw new ServiceUnavailableException("The identity provider is unreachable");
        }
    }

    // ---------------------------------------------------------------- internals

    private TokenResponse requestTokens(MultiValueMap<String, String> form, String invalidMessage) {
        Map<String, Object> body;
        try {
            body = client.post()
                    .uri(properties.tokenEndpoint())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError,
                            (request, response) -> {
                                throw new UnauthorizedException(invalidMessage);
                            })
                    .onStatus(HttpStatusCode::is5xxServerError,
                            (request, response) -> {
                                throw new ServiceUnavailableException(
                                        "The identity provider is unreachable");
                            })
                    .body(JSON_OBJECT);
        } catch (ResourceAccessException ex) {
            throw new ServiceUnavailableException("The identity provider is unreachable");
        }

        String accessToken = asString(body, "access_token");
        String refreshToken = asString(body, "refresh_token");
        if (!StringUtils.hasText(accessToken) || !StringUtils.hasText(refreshToken)) {
            throw new ServiceUnavailableException("The identity provider returned an incomplete session");
        }
        return new TokenResponse(
                accessToken,
                refreshToken,
                asString(body, "id_token"),
                asLong(body, "expires_in"),
                StringUtils.hasText(asString(body, "token_type")) ? asString(body, "token_type") : "Bearer");
    }

    /** Client-credentials grant of the confidential client's service account. */
    private String serviceAccountToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());

        Map<String, Object> body;
        try {
            body = client.post()
                    .uri(properties.tokenEndpoint())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .onStatus(HttpStatusCode::isError,
                            (request, response) -> {
                                throw new ServiceUnavailableException(
                                        "The Keycloak service account lacks the required permissions");
                            })
                    .body(JSON_OBJECT);
        } catch (ResourceAccessException ex) {
            throw new ServiceUnavailableException("The identity provider is unreachable");
        }

        String token = asString(body, "access_token");
        if (!StringUtils.hasText(token)) {
            throw new ServiceUnavailableException(
                    "The Keycloak service account lacks the required permissions");
        }
        return token;
    }

    private void requireConfigured() {
        if (!properties.configured()) {
            throw new ServiceUnavailableException(
                    "Keycloak is not configured: set splitpay.auth.client-id and splitpay.auth.client-secret");
        }
    }

    private static String asString(Map<String, Object> map, String key) {
        if (map == null) {
            return null;
        }
        Object value = map.get(key);
        return value instanceof String text ? text : null;
    }

    private static long asLong(Map<String, Object> map, String key) {
        if (map == null) {
            return 0L;
        }
        Object value = map.get(key);
        return value instanceof Number number ? number.longValue() : 0L;
    }
}
