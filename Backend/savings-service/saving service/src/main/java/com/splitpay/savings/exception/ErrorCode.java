package com.splitpay.savings.exception;

import org.springframework.http.HttpStatus;

/**
 * Codes d'erreur exposes par l'API (champ `code` du format d'erreur unique).
 */
public enum ErrorCode {

    VALIDATION_ERROR,
    INVALID_ARGUMENT,
    INVALID_SORT_FIELD,
    MALFORMED_REQUEST,
    UNAUTHORIZED,
    FORBIDDEN,
    KYC_REQUIRED,
    RESOURCE_NOT_FOUND,
    GOAL_NOT_EDITABLE,
    GOAL_NAME_DUPLICATE,
    GOAL_LIMIT_REACHED,
    TARGET_BELOW_CURRENT,
    CONTRIBUTION_NOT_EDITABLE,
    INVALID_AMOUNT,
    DATA_CONFLICT,
    INSUFFICIENT_FUNDS,
    UPSTREAM_UNAVAILABLE,
    INTERNAL_ERROR;

    public HttpStatus defaultStatus() {
        return switch (this) {
            case RESOURCE_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case UNAUTHORIZED -> HttpStatus.UNAUTHORIZED;
            case FORBIDDEN, KYC_REQUIRED -> HttpStatus.FORBIDDEN;
            case GOAL_NOT_EDITABLE, GOAL_NAME_DUPLICATE, GOAL_LIMIT_REACHED,
                    CONTRIBUTION_NOT_EDITABLE, DATA_CONFLICT -> HttpStatus.CONFLICT;
            case INSUFFICIENT_FUNDS -> HttpStatus.UNPROCESSABLE_ENTITY;
            case UPSTREAM_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case INTERNAL_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR;
            default -> HttpStatus.BAD_REQUEST;
        };
    }
}
