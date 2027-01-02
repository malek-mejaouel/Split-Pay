package com.splitpay.budget.dto.error;

import com.splitpay.budget.exception.ErrorCode;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;

/**
 * Format d'erreur unique de l'API :
 * { timestamp, status, error, code, message, path, errors[] }.
 * {@code reason} (422 seulement) : code court lu par settlement-service quand un transfert est refuse.
 */
@Schema(name = "ErrorResponse", description = "Format d'erreur unique de l'API")
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        ErrorCode code,
        String message,
        String path,
        List<FieldValidationError> errors,
        @JsonInclude(JsonInclude.Include.NON_NULL) String reason
) {

    public static ErrorResponse of(HttpStatus status, ErrorCode code, String message, String path,
                                   List<FieldValidationError> errors) {
        return new ErrorResponse(
                Instant.now(),
                status.value(),
                status.getReasonPhrase(),
                code,
                message,
                path,
                errors == null ? List.of() : errors,
                status == HttpStatus.UNPROCESSABLE_ENTITY ? code.name() : null);
    }
}
