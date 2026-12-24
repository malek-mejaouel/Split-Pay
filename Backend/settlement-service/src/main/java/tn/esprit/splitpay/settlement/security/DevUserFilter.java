package tn.esprit.splitpay.settlement.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * DEV ONLY - replaces the Keycloak JWT with the {@code X-Dev-User} header, like savings-service.
 * <ul>
 *   <li>a seeded identity name ({@code dev-alice}, ...) maps to the same UUID as the
 *       account-service dev seed;</li>
 *   <li>a raw UUID (what the front-end sends: the id returned by {@code GET /api/users/me}) is used as is;</li>
 *   <li>anything else, or no header, falls back to {@link #DEFAULT_USER}.</li>
 * </ul>
 * A request carrying a bearer token is left alone: the caller signed in with Keycloak, so the token
 * decides who they are. Otherwise every signed-in user would be treated as {@link #DEFAULT_USER}.
 * Only added to the filter chain by the "dev" profile.
 */
public class DevUserFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Dev-User";
    public static final String DEFAULT_USER = "dev-alice";

    /** Seeded identities (account-service sql/schema.sql) and their SplitPay id + role. */
    private static final Map<String, Seed> SEEDED_USERS = Map.of(
            "dev-alice", new Seed(UUID.fromString("11111111-1111-1111-1111-111111111111"), "STUDENT"),
            "dev-bob", new Seed(UUID.fromString("22222222-2222-2222-2222-222222222222"), "STUDENT"),
            "dev-chloe", new Seed(UUID.fromString("33333333-3333-3333-3333-333333333333"), "STUDENT"),
            "dev-admin", new Seed(UUID.fromString("44444444-4444-4444-4444-444444444444"), "ADMIN")
    );

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        return authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String identity = request.getHeader(HEADER);
        identity = identity == null || identity.isBlank() ? DEFAULT_USER : identity.trim();
        Seed seed = resolve(identity);

        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                seed.userId().toString(), null, List.of(new SimpleGrantedAuthority("ROLE_" + seed.role())));
        // Keep the raw header so the Feign relay forwards the very same value downstream.
        authentication.setDetails(identity);

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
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
        } catch (IllegalArgumentException e) {
            return SEEDED_USERS.get(DEFAULT_USER);
        }
    }

    private record Seed(UUID userId, String role) {
    }
}
