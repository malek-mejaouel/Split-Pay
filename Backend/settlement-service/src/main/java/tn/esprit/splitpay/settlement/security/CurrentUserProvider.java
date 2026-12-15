package tn.esprit.splitpay.settlement.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tn.esprit.splitpay.settlement.exception.UnauthorizedException;

/**
 * Who is calling. For now the id comes from the X-User-Id header (set by the Gateway / Postman).
 * Phase 10: switch to Keycloak by reading jwt.getSubject() here; nothing else changes.
 */
@Component
public class CurrentUserProvider {

    public static final String HEADER = "X-User-Id";

    public Long currentUserId() {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            throw new UnauthorizedException("No HTTP request in context");
        }
        HttpServletRequest request = attrs.getRequest();
        String raw = request.getHeader(HEADER);
        if (raw == null || raw.isBlank()) {
            throw new UnauthorizedException("Missing " + HEADER + " header");
        }
        try {
            return Long.valueOf(raw.trim());
        } catch (NumberFormatException e) {
            throw new UnauthorizedException("Invalid " + HEADER + " header: " + raw);
        }
    }
}
