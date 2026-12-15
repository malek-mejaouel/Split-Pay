package tn.esprit.splitpay.user.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoders;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.SecurityContextHolderFilter;

import java.util.Collection;
import java.util.List;

/**
 * Two mutually exclusive security profiles:
 * <ul>
 *   <li>default (no profile): OAuth2 resource server validating Keycloak JWTs;</li>
 *   <li>{@code dev}: the same contract, but the identity comes from the
 *       {@code X-Dev-User} header so the service runs without Keycloak.</li>
 * </ul>
 * Only one of them can ever be active, and the dev one shouts in the logs.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    /**
     * Endpoints reachable without a token: health probes, the API docs, and the
     * backend-mediated auth endpoints (the caller has no token yet, or only a
     * refresh token carried in the body).
     */
    private static final String[] PUBLIC_PATHS = {
            "/actuator/health", "/actuator/health/**", "/actuator/info",
            "/v3/api-docs", "/v3/api-docs/**",
            "/swagger-ui.html", "/swagger-ui/**",
            "/api/auth/**"
    };

    // ---------------------------------------------------------------- default profile

    @Bean
    @Profile("!dev | keycloak")
    SecurityFilterChain keycloakSecurityFilterChain(HttpSecurity http,
                                                    JwtAuthenticationConverter keycloakJwtAuthenticationConverter,
                                                    JsonSecurityErrorHandler securityErrorHandler) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_PATHS).permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(keycloakJwtAuthenticationConverter))
                        .authenticationEntryPoint(securityErrorHandler))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(securityErrorHandler)
                        .accessDeniedHandler(securityErrorHandler));
        return http.build();
    }

    /**
     * Built from our own property (not the standard
     * spring.security.oauth2.resourceserver.jwt.issuer-uri) so that Spring Boot
     * cannot eagerly create a decoder - and hit Keycloak - in the dev profile.
     */
    @Bean
    @Profile("!dev | keycloak")
    JwtDecoder jwtDecoder(@Value("${splitpay.security.issuer-uri}") String issuerUri) {
        return JwtDecoders.fromIssuerLocation(issuerUri);
    }

    /** Maps Keycloak's realm_access.roles to Spring ROLE_* authorities. */
    @Bean
    @Profile("!dev | keycloak")
    JwtAuthenticationConverter keycloakJwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setPrincipalClaimName("sub");
        converter.setJwtGrantedAuthoritiesConverter(jwt -> realmRoles(jwt));
        return converter;
    }

    private static Collection<GrantedAuthority> realmRoles(Jwt jwt) {
        Object realmAccess = jwt.getClaim("realm_access");
        if (!(realmAccess instanceof java.util.Map<?, ?> realm) || !(realm.get("roles") instanceof Collection<?> roles)) {
            return List.of();
        }
        return roles.stream()
                .map(Object::toString)
                .map(role -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + role))
                .toList();
    }

    // ---------------------------------------------------------------- dev profile

    @Bean
    @Profile("dev & !keycloak")
    SecurityFilterChain devSecurityFilterChain(HttpSecurity http,
                                               JsonSecurityErrorHandler securityErrorHandler) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_PATHS).permitAll()
                        .anyRequest().authenticated())
                // after SecurityContextHolderFilter so our context is not wiped afterwards
                .addFilterAfter(new DevUserFilter(), SecurityContextHolderFilter.class)
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(securityErrorHandler)
                        .accessDeniedHandler(securityErrorHandler));
        return http.build();
    }

    @Bean
    @Profile("dev & !keycloak")
    ApplicationRunner devSecurityWarning() {
        return args -> {
            log.warn("=========================================================================");
            log.warn("DEV SECURITY ENABLED - never use in production");
            log.warn("The X-Dev-User header replaces the Keycloak JWT (default: {})", DevUserFilter.DEFAULT_USER);
            log.warn("=========================================================================");
        };
    }
}
