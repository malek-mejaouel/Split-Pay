package tn.esprit.splitpay.recurring.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import tn.esprit.splitpay.recurring.client.ExpenseClientException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public org.springframework.http.ResponseEntity<Map<String, Object>> handleValidation(
            MethodArgumentNotValidException exception, HttpServletRequest request) {
        String message = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + " : " + error.getDefaultMessage())
                .distinct()
                .collect(Collectors.joining("; "));
        return response(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public org.springframework.http.ResponseEntity<Map<String, Object>> handleConstraintViolation(
            ConstraintViolationException exception, HttpServletRequest request) {
        String message = exception.getConstraintViolations().stream()
                .map(violation -> violation.getPropertyPath() + " : " + violation.getMessage())
                .collect(Collectors.joining("; "));
        return response(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message, request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public org.springframework.http.ResponseEntity<Map<String, Object>> handleTypeMismatch(
            MethodArgumentTypeMismatchException exception, HttpServletRequest request) {
        String message = exception.getRequiredType() == java.util.UUID.class
                ? "L'identifiant doit être un UUID valide"
                : "Le paramètre « " + exception.getName() + " » est invalide";
        return response(HttpStatus.BAD_REQUEST, "INVALID_PARAMETER", message, request);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public org.springframework.http.ResponseEntity<Map<String, Object>> handleMissingParameter(
            MissingServletRequestParameterException exception, HttpServletRequest request) {
        String message = "Le paramètre « " + exception.getParameterName() + " » est obligatoire";
        return response(HttpStatus.BAD_REQUEST, "INVALID_PARAMETER", message, request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public org.springframework.http.ResponseEntity<Map<String, Object>> handleUnreadableMessage(
            HttpMessageNotReadableException exception, HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, "INVALID_JSON", "Le JSON ou une valeur d'énumération est invalide", request);
    }

    @ExceptionHandler(RecurringNotFoundException.class)
    public org.springframework.http.ResponseEntity<Map<String, Object>> handleNotFound(
            RecurringNotFoundException exception, HttpServletRequest request) {
        return response(HttpStatus.NOT_FOUND, "RECURRING_NOT_FOUND", exception.getMessage(), request);
    }

    @ExceptionHandler(UnauthorizedException.class)
    public org.springframework.http.ResponseEntity<Map<String, Object>> handleUnauthorized(
            UnauthorizedException exception, HttpServletRequest request) {
        return response(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", exception.getMessage(), request);
    }

    @ExceptionHandler(UserServiceUnavailableException.class)
    public org.springframework.http.ResponseEntity<Map<String, Object>> handleUserServiceUnavailable(
            UserServiceUnavailableException exception, HttpServletRequest request) {
        return response(HttpStatus.SERVICE_UNAVAILABLE, "USER_SERVICE_UNAVAILABLE", exception.getMessage(), request);
    }

    @ExceptionHandler(ForbiddenOperationException.class)
    public org.springframework.http.ResponseEntity<Map<String, Object>> handleForbidden(
            ForbiddenOperationException exception, HttpServletRequest request) {
        return response(HttpStatus.FORBIDDEN, "FORBIDDEN", exception.getMessage(), request);
    }

    @ExceptionHandler(DuplicateRecurringException.class)
    public org.springframework.http.ResponseEntity<Map<String, Object>> handleDuplicate(
            DuplicateRecurringException exception, HttpServletRequest request) {
        return response(HttpStatus.CONFLICT, "DUPLICATE_RECURRING", exception.getMessage(), request);
    }

    @ExceptionHandler(InvalidInputException.class)
    public org.springframework.http.ResponseEntity<Map<String, Object>> handleInvalidInput(
            InvalidInputException exception, HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, "INVALID_INPUT", exception.getMessage(), request);
    }

    @ExceptionHandler(ConflictOperationException.class)
    public org.springframework.http.ResponseEntity<Map<String, Object>> handleConflict(
            ConflictOperationException exception, HttpServletRequest request) {
        return response(HttpStatus.CONFLICT, "CONFLICT", exception.getMessage(), request);
    }

    @ExceptionHandler(ExpenseClientException.class)
    public org.springframework.http.ResponseEntity<Map<String, Object>> handleExpenseClientFailure(
            ExpenseClientException exception, HttpServletRequest request) {
        return response(HttpStatus.BAD_GATEWAY, "EXPENSE_CREATION_FAILED", exception.getMessage(), request);
    }

    @ExceptionHandler(Exception.class)
    public org.springframework.http.ResponseEntity<Map<String, Object>> handleUnexpected(
            Exception exception, HttpServletRequest request) {
        return response(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "Une erreur interne est survenue", request);
    }

    private org.springframework.http.ResponseEntity<Map<String, Object>> response(
            HttpStatus status, String code, String message, HttpServletRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now());
        body.put("status", status.value());
        body.put("error", status.getReasonPhrase());
        body.put("code", code);
        body.put("message", message);
        body.put("path", request.getRequestURI());
        return org.springframework.http.ResponseEntity.status(status).body(body);
    }
}
