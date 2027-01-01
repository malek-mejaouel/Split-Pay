package tn.esprit.splitpay.recurring.security;

import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import tn.esprit.splitpay.recurring.exception.UnauthorizedException;

import java.util.UUID;

/** Profil dev : {@link DevUserFilter} a déjà placé l'UUID SplitPay dans le {@code sub}. */
@Component
@Profile("dev & !keycloak")
public class DevCurrentUserProvider implements CurrentUserProvider {
    @Override
    public UUID requireUserId(Jwt jwt) {
        if (jwt == null) {
            throw new UnauthorizedException("Authentification requise");
        }
        return UUID.fromString(jwt.getSubject());
    }
}
