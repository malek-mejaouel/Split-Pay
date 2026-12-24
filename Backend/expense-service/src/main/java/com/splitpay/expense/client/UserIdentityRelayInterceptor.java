package com.splitpay.expense.client;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Relaie l'identite de l'utilisateur vers les services appeles : le JWT Keycloak (Authorization)
 * ou, en profil dev de l'equipe, l'en-tete X-Dev-User. Sans cela, Account Service repond 401.
 * La valeur du jeton n'est jamais journalisee.
 */
@Component
public class UserIdentityRelayInterceptor implements RequestInterceptor {

    static final String DEV_USER_HEADER = "X-Dev-User";

    @Override
    public void apply(RequestTemplate template) {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return; // appel hors requete HTTP (ex. consommateur RabbitMQ)
        }
        for (String name : new String[]{HttpHeaders.AUTHORIZATION, DEV_USER_HEADER}) {
            String value = attributes.getRequest().getHeader(name);
            if (value != null && !value.isBlank()) {
                template.header(name, value);
            }
        }
    }
}
