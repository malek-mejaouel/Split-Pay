package tn.esprit.splitpay.settlement.security;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import tn.esprit.splitpay.settlement.client.UserClient;
import tn.esprit.splitpay.settlement.exception.UnauthorizedException;

import java.util.UUID;

/**
 * Who is calling, as a SplitPay user id (UUID). Same contract as the other services:
 * <ul>
 *   <li>Keycloak JWT (default / keycloak profiles): the token subject is resolved to the
 *       SplitPay profile id through user-service {@code GET /api/users/me};</li>
 *   <li>dev profile: {@link DevUserFilter} already put the SplitPay id in the authentication name.</li>
 * </ul>
 * A user id is never read from a path variable or a request body.
 */
@Component
public class CurrentUserProvider {

    private final UserClient userClient;

    public CurrentUserProvider(UserClient userClient) {
        this.userClient = userClient;
    }

    public UUID currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new UnauthorizedException("Authentication is required");
        }
        if (authentication instanceof JwtAuthenticationToken) {
            var profile = userClient.getCurrentUser();
            if (profile == null || profile.id() == null) {
                throw new UnauthorizedException("No SplitPay profile is linked to this identity");
            }
            return profile.id();
        }
        try {
            return UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException e) {
            throw new UnauthorizedException("The authenticated user id is not a valid UUID");
        }
    }
}
