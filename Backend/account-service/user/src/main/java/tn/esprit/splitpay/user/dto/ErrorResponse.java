package tn.esprit.splitpay.user.dto;

import java.time.Instant;

/**
 * Uniform error body returned by the API and by the security layer:
 * {timestamp, status, error, code, message, path}.
 */
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String code,
        String message,
        String path
) {
}
