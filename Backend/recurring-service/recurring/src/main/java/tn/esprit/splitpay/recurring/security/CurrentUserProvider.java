package tn.esprit.splitpay.recurring.security;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

/** Identifiant de profil SplitPay (UUID) de l'appelant ; jamais lu dans l'URL ni dans le corps. */
public interface CurrentUserProvider {
    UUID requireUserId(Jwt jwt);
}
