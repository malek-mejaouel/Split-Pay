package com.splitpay.budget.exception;

import org.springframework.http.HttpStatus;

/** Codes d'erreur exposes par l'API (champ `code` du format d'erreur unique). */
public enum ErrorCode {

    VALIDATION_ERROR,
    INVALID_ARGUMENT,
    MALFORMED_REQUEST,
    INVALID_AMOUNT,
    INVALID_PERIOD,
    UNAUTHORIZED,
    FORBIDDEN,
    NOT_GROUP_MEMBER,
    RESOURCE_NOT_FOUND,
    BUDGET_NOT_EDITABLE,
    BUDGET_PERIOD_OVERLAP,
    CATEGORY_NAME_DUPLICATE,
    ALLOCATION_EXCEEDS_TOTAL,
    DATA_CONFLICT,
    /** Portefeuille : solde inferieur au montant. */
    INSUFFICIENT_FUNDS,
    CURRENCY_MISMATCH,
    TOP_UP_LIMIT_EXCEEDED,
    SELF_TRANSFER,
    /** Cle d'idempotence deja utilisee pour un autre montant. */
    IDEMPOTENCY_CONFLICT,
    UPSTREAM_UNAVAILABLE,
    INTERNAL_ERROR;

    public HttpStatus defaultStatus() {
        return switch (this) {
            case RESOURCE_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case UNAUTHORIZED -> HttpStatus.UNAUTHORIZED;
            case FORBIDDEN, NOT_GROUP_MEMBER -> HttpStatus.FORBIDDEN;
            case BUDGET_NOT_EDITABLE, BUDGET_PERIOD_OVERLAP, CATEGORY_NAME_DUPLICATE,
                    ALLOCATION_EXCEEDS_TOTAL, DATA_CONFLICT, IDEMPOTENCY_CONFLICT -> HttpStatus.CONFLICT;
            case INSUFFICIENT_FUNDS, CURRENCY_MISMATCH, TOP_UP_LIMIT_EXCEEDED, SELF_TRANSFER ->
                    HttpStatus.UNPROCESSABLE_ENTITY;
            case UPSTREAM_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case INTERNAL_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR;
            default -> HttpStatus.BAD_REQUEST;
        };
    }
}
