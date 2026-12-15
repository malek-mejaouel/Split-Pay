package com.splitpay.savings.client;

import com.splitpay.savings.security.DevUserFilter;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Variante dev du relais d'identite : en l'absence de JWT, l'entete
 * {@code X-Dev-User} d'origine est propagee au user-service afin qu'il applique
 * les memes regles qu'une requete directe.
 */
@Component
@Profile("dev & !keycloak")
public class FeignDevHeaderInterceptor implements RequestInterceptor {

    @Override
    public void apply(RequestTemplate template) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getDetails() instanceof String identity
                && !identity.isBlank()) {
            template.header(DevUserFilter.HEADER, identity);
        }
    }
}
