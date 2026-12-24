package tn.esprit.splitpay.user.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * DEV ONLY - replaces the Keycloak JWT with the {@code X-Dev-User} header.
 * <p>
 * The resulting authentication has exactly the same shape as the JWT one, so
 * every controller and service is written once: the principal name is the
 * Keycloak id and the authorities are ROLE_STUDENT / ROLE_ADMIN.
 * <p>
 * This filter is only ever added to the chain by the "dev" profile.
 */
public class DevUserFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Dev-User";
    public static final String DEFAULT_USER = "dev-alice";

    /** Seeded identities and their role. Unknown values behave as STUDENT. */
    private static final Map<String, String> SEEDED_ROLES = Map.of(
            "dev-alice", "STUDENT",
            "dev-bob", "STUDENT",
            "dev-chloe", "STUDENT",
            "dev-admin", "ADMIN",
            "malekmej@gmail.com", "ADMIN"
    );

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String identity = request.getHeader(HEADER);
        if (identity == null || identity.isBlank()) {
            identity = DEFAULT_USER;
        }
        identity = identity.trim();

        String role = SEEDED_ROLES.getOrDefault(identity, "STUDENT");
        List<SimpleGrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("ROLE_" + role));

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(identity, null, authorities));
        SecurityContextHolder.setContext(context);

        filterChain.doFilter(request, response);
    }
}
