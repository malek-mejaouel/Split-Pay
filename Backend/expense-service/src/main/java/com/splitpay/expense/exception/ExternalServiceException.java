package com.splitpay.expense.exception;

/** Un microservice appele (Group Service...) est indisponible -> HTTP 503. */
public class ExternalServiceException extends RuntimeException {
    public ExternalServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
