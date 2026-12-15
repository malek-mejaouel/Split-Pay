package tn.esprit.splitpay.user.security;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import tn.esprit.splitpay.user.entity.User;
import tn.esprit.splitpay.user.exception.ResourceNotFoundException;
import tn.esprit.splitpay.user.exception.UnauthorizedException;
import tn.esprit.splitpay.user.repository.UserRepository;

import java.util.UUID;

/**
 * Resolves the SplitPay identity behind the current request.
 * <p>
 * Both security profiles expose the Keycloak subject as the authentication name
 * (Spring's default principal claim is "sub"), so the rest of the application
 * never reads the raw header or the raw token: it asks this component.
 * A user id is therefore ALWAYS derived from the authenticated identity and can
 * never be spoofed through a path variable or a request body.
 */
@Component
public class CurrentUserProvider {

    private final UserRepository userRepository;

    public CurrentUserProvider(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /** The Keycloak "sub" of the caller. Never logged. */
    public String keycloakId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new UnauthorizedException("Authentication is required to access this resource");
        }
        return authentication.getName();
    }

    /** True only when the Keycloak token verifies the same email being linked. */
    public boolean hasVerifiedEmail(String email) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)
                || !Boolean.TRUE.equals(jwtAuthentication.getToken().getClaimAsBoolean("email_verified"))) {
            return false;
        }
        String tokenEmail = jwtAuthentication.getToken().getClaimAsString("email");
        return tokenEmail != null && tokenEmail.equalsIgnoreCase(email.trim());
    }

    public boolean isKeycloakAuthentication() {
        return SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken;
    }

    public boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null
                && authentication.getAuthorities().stream()
                        .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }

    /**
     * The local SplitPay profile of the caller. A Keycloak account that has not
     * called POST /api/users yet has no profile: that is a 404, not a 401.
     */
    public User requireCurrentUser() {
        String keycloakId = keycloakId();
        return userRepository.findByKeycloakId(keycloakId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No SplitPay profile is linked to this identity, create it with POST /api/users"));
    }

    public UUID requireCurrentUserId() {
        return requireCurrentUser().getId();
    }
}
