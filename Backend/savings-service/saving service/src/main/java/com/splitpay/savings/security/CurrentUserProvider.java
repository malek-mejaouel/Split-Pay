package com.splitpay.savings.security;

import com.splitpay.savings.client.UserClient;
import com.splitpay.savings.exception.UnauthorizedException;
import java.util.UUID;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Extraction de l'identifiant utilisateur depuis l'identite authentifiee.
 * <p>
 * Les deux profils de securite exposent le SplitPay user id (UUID) comme nom de
 * l'authentification : le claim {@code sub} pour le JWT Keycloak, l'entete
 * {@code X-Dev-User} en dev. Le reste de l'application n'accede donc jamais
 * directement au jeton.
 */
@Component
public class CurrentUserProvider {

    private final UserClient userClient;

    public CurrentUserProvider(UserClient userClient) {
        this.userClient = userClient;
    }

    public UUID requireUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new UnauthorizedException("Authentification requise.");
        }
        String name = authentication.getName();
        if (name == null || name.isBlank()) {
            throw new UnauthorizedException("L'identite authentifiee est vide.");
        }
        if (authentication instanceof JwtAuthenticationToken) {
            var profile = userClient.getCurrentUser();
            if (profile == null || profile.id() == null) {
                throw new UnauthorizedException("Aucun profil SplitPay n'est lie a cette identite.");
            }
            return profile.id();
        }
        try {
            return UUID.fromString(name);
        } catch (IllegalArgumentException ex) {
            throw new UnauthorizedException("L'identifiant de l'utilisateur n'est pas un UUID valide.");
        }
    }

    /** True when the authenticated identity carries ROLE_ADMIN. */
    public boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null
                && authentication.getAuthorities().stream()
                        .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }
}
