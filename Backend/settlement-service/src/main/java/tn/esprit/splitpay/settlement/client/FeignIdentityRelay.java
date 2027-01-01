package tn.esprit.splitpay.settlement.client;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import tn.esprit.splitpay.settlement.security.DevUserFilter;

/**
 * Forwards the caller's identity to the services Settlement calls (wallet, expense, user), so they apply
 * their own authorization rules: the bearer token with Keycloak, the original X-Dev-User header in dev.
 * Calls made from a RabbitMQ listener carry no user identity. The token is never logged.
 */
@Component
public class FeignIdentityRelay implements RequestInterceptor {

    @Override
    public void apply(RequestTemplate template) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwt) {
            template.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt.getToken().getTokenValue());
        } else if (authentication != null && authentication.getDetails() instanceof String identity
                && !identity.isBlank()) {
            template.header(DevUserFilter.HEADER, identity);
        }
    }
}
