package tn.esprit.splitpay.user.client;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Relays the caller's bearer token to downstream services so they can apply
 * their own authorization rules.
 * <p>
 * Enabled in the default profile only: in dev there is no JWT to relay.
 * The token value is never logged.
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
