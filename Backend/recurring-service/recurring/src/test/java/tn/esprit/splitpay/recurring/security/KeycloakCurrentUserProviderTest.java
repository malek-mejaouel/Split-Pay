package tn.esprit.splitpay.recurring.security;

import feign.FeignException;
import feign.Request;
import feign.RequestTemplate;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import tn.esprit.splitpay.recurring.client.UserClient;
import tn.esprit.splitpay.recurring.exception.UnauthorizedException;
import tn.esprit.splitpay.recurring.exception.UserServiceUnavailableException;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class KeycloakCurrentUserProviderTest {
    private static final Request REQUEST = Request.create(
            Request.HttpMethod.GET, "/api/users/me", Map.of(), null, new RequestTemplate());

    private final UserClient userClient = mock(UserClient.class);
    private final CurrentUserProvider provider = new KeycloakCurrentUserProvider(userClient);
    private final Jwt jwt = Jwt.withTokenValue("token").header("alg", "none")
            .subject(UUID.randomUUID().toString()).build();

    @Test
    void returnsTheSplitPayProfileIdInsteadOfTheKeycloakSubject() {
        UUID profileId = UUID.randomUUID();
        when(userClient.getCurrentUser()).thenReturn(new UserClient.CurrentUser(profileId));

        assertEquals(profileId, provider.requireUserId(jwt));
    }

    @Test
    void rejectsAnIdentityWithoutProfile() {
        when(userClient.getCurrentUser()).thenThrow(new FeignException.NotFound("", REQUEST, null, null));

        assertThrows(UnauthorizedException.class, () -> provider.requireUserId(jwt));
    }

    @Test
    void rejectsAnEmptyProfile() {
        when(userClient.getCurrentUser()).thenReturn(new UserClient.CurrentUser(null));

        assertThrows(UnauthorizedException.class, () -> provider.requireUserId(jwt));
    }

    @Test
    void reportsAnUnavailableUserService() {
        when(userClient.getCurrentUser())
                .thenThrow(new FeignException.ServiceUnavailable("", REQUEST, null, null));

        assertThrows(UserServiceUnavailableException.class, () -> provider.requireUserId(jwt));
    }
}
