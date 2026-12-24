package tn.esprit.splitpay.recurring.security;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import tn.esprit.splitpay.recurring.client.UserClient;
import tn.esprit.splitpay.recurring.exception.UnauthorizedException;
import tn.esprit.splitpay.recurring.exception.UserServiceUnavailableException;

import java.util.UUID;

/**
 * Le {@code sub} d'un JWT Keycloak n'est pas l'identifiant SplitPay : il est résolu par le
 * user-service ({@code GET /api/users/me}), comme dans settlement-service et savings-service.
 */
@Component
@Profile("!dev | keycloak")
public class KeycloakCurrentUserProvider implements CurrentUserProvider {
    private static final Logger LOGGER = LoggerFactory.getLogger(KeycloakCurrentUserProvider.class);

    private final UserClient userClient;

    public KeycloakCurrentUserProvider(UserClient userClient) {
        this.userClient = userClient;
    }

    @Override
    public UUID requireUserId(Jwt jwt) {
        if (jwt == null) {
            throw new UnauthorizedException("Authentification requise");
        }
        UserClient.CurrentUser profile;
        try {
            profile = userClient.getCurrentUser();
        } catch (FeignException.NotFound | FeignException.Unauthorized exception) {
            throw noProfile();
        } catch (FeignException exception) {
            LOGGER.warn("Échec de la résolution du profil SplitPay : {}", exception.getMessage());
            throw new UserServiceUnavailableException(exception);
        }
        if (profile == null || profile.id() == null) {
            throw noProfile();
        }
        return profile.id();
    }

    private static UnauthorizedException noProfile() {
        return new UnauthorizedException("Aucun profil SplitPay n'est lié à cette identité");
    }
}
