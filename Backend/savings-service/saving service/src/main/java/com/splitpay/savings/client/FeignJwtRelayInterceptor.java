package com.splitpay.savings.client;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Relaie le jeton bearer de l'appelant vers les services en aval afin qu'ils
 * appliquent leurs propres regles d'autorisation.
 * <p>
 * Actif uniquement dans le profil par defaut : en dev il n'y a pas de JWT a
 * relayer (voir {@link FeignDevHeaderInterceptor}). Le jeton n'est jamais logue.
 */
@Component
@Profile("!dev | keycloak")
public class FeignJwtRelayInterceptor implements RequestInterceptor {

    @Override
    public void apply(RequestTemplate template) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwtAuthentication) {
            template.header(HttpHeaders.AUTHORIZATION,
                    "Bearer " + jwtAuthentication.getToken().getTokenValue());
        }
    }
}
