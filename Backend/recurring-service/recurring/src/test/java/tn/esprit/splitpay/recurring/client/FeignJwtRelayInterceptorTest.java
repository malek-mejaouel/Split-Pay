package tn.esprit.splitpay.recurring.client;

import feign.RequestTemplate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class FeignJwtRelayInterceptorTest {
    private final FeignJwtRelayInterceptor interceptor = new FeignJwtRelayInterceptor();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void relaysCurrentJwtAsBearerAuthorization() {
        Jwt jwt = Jwt.withTokenValue("user-access-token")
                .header("alg", "none")
                .subject("user-123")
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        RequestTemplate template = new RequestTemplate();

        interceptor.apply(template);

        assertEquals(List.of("Bearer user-access-token"), template.headers().get(HttpHeaders.AUTHORIZATION));
    }

    @Test
    void leavesAuthorizationUnsetWithoutJwtAuthentication() {
        RequestTemplate template = new RequestTemplate();

        interceptor.apply(template);

        assertFalse(template.headers().containsKey(HttpHeaders.AUTHORIZATION));
    }

    @Test
    void preservesAuthorizationAlreadyPassedExplicitly() {
        RequestTemplate template = new RequestTemplate();
        template.header(HttpHeaders.AUTHORIZATION, "Bearer explicit-token");

        interceptor.apply(template);

        assertEquals(List.of("Bearer explicit-token"), template.headers().get(HttpHeaders.AUTHORIZATION));
    }
}
