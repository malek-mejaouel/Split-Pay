package tn.esprit.splitpay.recurring.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * DEV UNIQUEMENT - remplace le JWT Keycloak par l'entête {@code X-Dev-User}, comme dans
 * les autres services :
 * <ul>
 *   <li>une identité de démonstration ({@code dev-alice}, ...) correspond au même UUID que
 *       le jeu de données de l'account-service ;</li>
 *   <li>un UUID est utilisé tel quel ;</li>
 *   <li>toute autre valeur, ou l'absence d'entête, retombe sur {@link #DEFAULT_USER}.</li>
 * </ul>
 * Les contrôleurs lisent un {@link Jwt} : le filtre en construit un factice (non signé) dont le
 * {@code sub} est l'UUID et dont la valeur est l'identité, que
 * {@code FeignDevHeaderInterceptor} retransmet en aval.
 */
public class DevUserFilter extends OncePerRequestFilter {
    public static final String HEADER = "X-Dev-User";
    public static final String DEFAULT_USER = "dev-alice";

    /** Identités du script sql/schema.sql de l'account-service. */
    private static final Map<String, Seed> SEEDED_USERS = Map.of(
            "dev-alice", new Seed(UUID.fromString("11111111-1111-1111-1111-111111111111"), "STUDENT"),
            "dev-bob", new Seed(UUID.fromString("22222222-2222-2222-2222-222222222222"), "STUDENT"),
            "dev-chloe", new Seed(UUID.fromString("33333333-3333-3333-3333-333333333333"), "STUDENT"),
            "dev-admin", new Seed(UUID.fromString("44444444-4444-4444-4444-444444444444"), "ADMIN"));

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(HEADER);
        String identity = header == null || header.isBlank() ? DEFAULT_USER : header.trim();
        Seed seed = resolve(identity);

        Jwt jwt = Jwt.withTokenValue(identity)
                .header("alg", "none")
                .subject(seed.userId().toString())
                .build();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new JwtAuthenticationToken(
                jwt, List.of(new SimpleGrantedAuthority("ROLE_" + seed.role()))));
        SecurityContextHolder.setContext(context);
        filterChain.doFilter(request, response);
    }

    private static Seed resolve(String identity) {
        Seed seeded = SEEDED_USERS.get(identity);
        if (seeded != null) {
            return seeded;
        }
        try {
            return new Seed(UUID.fromString(identity), "STUDENT");
        } catch (IllegalArgumentException exception) {
            return SEEDED_USERS.get(DEFAULT_USER);
        }
    }

    private record Seed(UUID userId, String role) {
    }
}
