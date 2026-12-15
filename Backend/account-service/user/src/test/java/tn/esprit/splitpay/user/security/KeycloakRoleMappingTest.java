package tn.esprit.splitpay.user.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Keycloak realm roles ({@code realm_access.roles}) must map to Spring
 * {@code ROLE_*} authorities so {@code hasRole('ADMIN')} keeps working.
 * <p>
 * The framework also attaches its own authentication-factor authority (e.g.
 * {@code FACTOR_BEARER}); these assertions target the realm-role authorities
 * our converter contributes.
 */
class KeycloakRoleMappingTest {

    private final JwtAuthenticationConverter converter =
            new SecurityConfig().keycloakJwtAuthenticationConverter();

    @Test
    void realmRoles_becomePrefixedAuthorities() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .claim("sub", "kc-123")
                .claim("realm_access", Map.of("roles", List.of("STUDENT", "ADMIN")))
                .build();

        Authentication authentication = converter.convert(jwt);

        assertThat(authentication).isNotNull();
        assertThat(authentication.getName()).isEqualTo("kc-123");
        assertThat(roleAuthorities(authentication))
                .containsExactlyInAnyOrder("ROLE_STUDENT", "ROLE_ADMIN");
    }

    @Test
    void tokenWithoutRealmAccess_hasNoRoleAuthorities() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .claim("sub", "kc-999")
                .build();

        Authentication authentication = converter.convert(jwt);

        assertThat(authentication).isNotNull();
        assertThat(roleAuthorities(authentication)).isEmpty();
    }

    /** Only the realm-role authorities; the framework adds a factor authority too. */
    private static List<String> roleAuthorities(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith("ROLE_"))
                .toList();
    }
}
