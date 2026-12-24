package com.splitpay.savings.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * DEV ONLY - replaces the Keycloak JWT with the {@code X-Dev-User} header.
 * <p>
 * Unlike the account-service, the savings service identifies a user by its
 * SplitPay id (a UUID), never by the Keycloak subject. The filter therefore
 * resolves the header to a SplitPay user id:
 * <ul>
 *   <li>a seeded identity name ({@code dev-alice}, ...) maps to the same UUID as
 *       the account-service dev seed, so the KYC call finds the user;</li>
 *   <li>a raw UUID is used as is;</li>
 *   <li>anything else falls back to {@link #DEFAULT_USER}.</li>
 * </ul>
 * This filter is only ever added to the chain by the "dev" profile.
 */
public class DevUserFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Dev-User";
    public static final String DEFAULT_USER = "dev-alice";

    /** Seeded identities (account-service sql/schema.sql) and their SplitPay id + role. */
    private static final Map<String, Seed> SEEDED_USERS = Map.of(
            "dev-alice", new Seed(UUID.fromString("11111111-1111-1111-1111-111111111111"), "STUDENT"),
            "dev-bob", new Seed(UUID.fromString("22222222-2222-2222-2222-222222222222"), "STUDENT"),
            "dev-chloe", new Seed(UUID.fromString("33333333-3333-3333-3333-333333333333"), "STUDENT"),
            "dev-admin", new Seed(UUID.fromString("44444444-4444-4444-4444-444444444444"), "ADMIN"),
            "malekmej@gmail.com", new Seed(UUID.fromString("94cda2cd-4ee6-4f5c-ae84-9a677e8e0e0c"), "ADMIN")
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

        Seed seed = resolve(identity);
        List<SimpleGrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("ROLE_" + seed.role()));

        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(seed.userId().toString(), null, authorities);
        // Keep the raw header so the Feign relay can forward the very same value.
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
        } catch (IllegalArgumentException ex) {
            return SEEDED_USERS.get(DEFAULT_USER);
        }
    }

    private record Seed(UUID userId, String role) {
    }
}
