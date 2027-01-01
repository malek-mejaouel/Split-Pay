package tn.esprit.splitpay.recurring.client;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import tn.esprit.splitpay.recurring.security.DevUserFilter;

/**
 * Variante dev du relais d'identité : le jeton factice de {@link DevUserFilter} n'est pas un vrai
 * JWT, il est donc remplacé par l'entête {@code X-Dev-User}. L'identité est lue dans la requête et
 * non dans le contexte de sécurité, absent du thread du circuit breaker.
 */
@Component
@Profile("dev & !keycloak")
public class FeignDevHeaderInterceptor implements RequestInterceptor {
    private static final String BEARER = "Bearer ";

    @Override
    public void apply(RequestTemplate template) {
        var authorization = template.headers().get(HttpHeaders.AUTHORIZATION);
        if (authorization == null) {
            return;
        }
        String identity = authorization.stream()
                .filter(value -> value.startsWith(BEARER))
                .map(value -> value.substring(BEARER.length()))
                .findFirst()
                .orElse(null);
        template.removeHeader(HttpHeaders.AUTHORIZATION);
        if (identity != null) {
            template.header(DevUserFilter.HEADER, identity);
        }
    }
}
