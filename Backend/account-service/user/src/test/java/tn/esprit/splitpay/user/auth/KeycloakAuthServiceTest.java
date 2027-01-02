package tn.esprit.splitpay.user.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tn.esprit.splitpay.user.dto.TokenResponse;
import tn.esprit.splitpay.user.exception.BadRequestException;
import tn.esprit.splitpay.user.exception.ConflictException;
import tn.esprit.splitpay.user.exception.UnauthorizedException;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Exercises the credential exchange with Keycloak without touching a real
 * realm, by stubbing the token / admin endpoints.
 */
class KeycloakAuthServiceTest {

    private static final String REALM = "http://localhost:8180/realms/splitpay";
    private static final String ADMIN = "http://localhost:8180/admin/realms/splitpay";
    private static final String TOKEN_ENDPOINT = REALM + "/protocol/openid-connect/token";
    private static final String USERS_ENDPOINT = ADMIN + "/users";

    private AuthProperties properties;
    private MockRestServiceServer server;
    private KeycloakAuthService service;

    @BeforeEach
    void setUp() {
        properties = new AuthProperties(REALM, ADMIN, "splitpay-web", "top-secret", "openid profile email");
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        service = new KeycloakAuthService(builder, properties);
    }

    @Test
    void login_withValidCredentials_returnsSignedTokens() {
        server.expect(requestTo(URI.create(TOKEN_ENDPOINT)))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {"access_token":"access-123","refresh_token":"refresh-456",
                         "id_token":"id-789","expires_in":300,"token_type":"Bearer"}
                        """, MediaType.APPLICATION_JSON));

        TokenResponse response = service.login("alice@splitpay.tn", "splitpay123");

        assertThat(response.accessToken()).isEqualTo("access-123");
        assertThat(response.refreshToken()).isEqualTo("refresh-456");
        assertThat(response.idToken()).isEqualTo("id-789");
        assertThat(response.expiresIn()).isEqualTo(300L);
        assertThat(response.tokenType()).isEqualTo("Bearer");
        server.verify();
    }

    @Test
    void login_withInvalidCredentials_throwsUnauthorized() {
        server.expect(requestTo(URI.create(TOKEN_ENDPOINT)))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> service.login("alice@splitpay.tn", "wrong-password"))
                .isInstanceOf(UnauthorizedException.class);
        server.verify();
    }

    @Test
    void refresh_withExpiredToken_throwsUnauthorized() {
        server.expect(requestTo(URI.create(TOKEN_ENDPOINT)))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));

        assertThatThrownBy(() -> service.refresh("stale-refresh-token"))
                .isInstanceOf(UnauthorizedException.class);
        server.verify();
    }

    @Test
    void provisionUser_usesServiceAccountThenCreatesTheUser() {
        server.expect(requestTo(URI.create(TOKEN_ENDPOINT)))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {"access_token":"admin-token","expires_in":300,"token_type":"Bearer"}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(URI.create(USERS_ENDPOINT)))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));

        assertThatCode(() -> service.provisionUser("new@splitpay.tn", "password123", "New", "User"))
                .doesNotThrowAnyException();
        server.verify();
    }

    @Test
    void provisionUser_whenEmailAlreadyRegistered_throwsConflict() {
        server.expect(requestTo(URI.create(TOKEN_ENDPOINT)))
                .andRespond(withSuccess("""
                        {"access_token":"admin-token","expires_in":300,"token_type":"Bearer"}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(URI.create(USERS_ENDPOINT)))
                .andRespond(withStatus(HttpStatus.CONFLICT));

        assertThatThrownBy(() -> service.provisionUser("alice@splitpay.tn", "password123", "Alice", "Doe"))
                .isInstanceOf(ConflictException.class);
        server.verify();
    }

    @Test
    void changePassword_checksTheCurrentOneThenResetsTheCallersPassword() {
        server.expect(requestTo(URI.create(TOKEN_ENDPOINT)))
                .andRespond(withSuccess("""
                        {"access_token":"a","refresh_token":"check-session","expires_in":300}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(URI.create(REALM + "/protocol/openid-connect/revoke")))
                .andRespond(withSuccess());
        server.expect(requestTo(URI.create(TOKEN_ENDPOINT)))
                .andRespond(withSuccess("""
                        {"access_token":"admin-token","expires_in":300}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(URI.create(USERS_ENDPOINT + "/kc-alice/reset-password")))
                .andExpect(method(HttpMethod.PUT))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        assertThatCode(() -> service.changePassword("kc-alice", "alice@splitpay.tn", "old-pass-1", "new-pass-1"))
                .doesNotThrowAnyException();
        server.verify();
    }

    @Test
    void changePassword_withWrongCurrentPassword_isABadRequestAndResetsNothing() {
        server.expect(requestTo(URI.create(TOKEN_ENDPOINT)))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> service.changePassword("kc-alice", "alice@splitpay.tn", "wrong", "new-pass-1"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("current password");
        server.verify();
    }

    @Test
    void changePassword_toTheSamePassword_isRefused() {
        assertThatThrownBy(() -> service.changePassword("kc-alice", "alice@splitpay.tn", "same-pass", "same-pass"))
                .isInstanceOf(BadRequestException.class);
        server.verify();
    }
}
