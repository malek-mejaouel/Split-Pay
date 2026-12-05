package com.splitpay.savings.security;

import com.splitpay.savings.exception.UnauthorizedException;
import java.util.UUID;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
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
        try {
            return UUID.fromString(name);
        } catch (IllegalArgumentException ex) {
            throw new UnauthorizedException("L'identifiant de l'utilisateur n'est pas un UUID valide.");
        }
    }
}
