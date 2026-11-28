package tn.esprit.splitpay.user.exception;

import org.springframework.http.HttpStatus;

/** 400 - the request is well formed but semantically invalid. */
public class BadRequestException extends ApiException {

    public BadRequestException(String message) {
        super(HttpStatus.BAD_REQUEST, "BAD_REQUEST", message);
    }

    public BadRequestException(String code, String message) {
        super(HttpStatus.BAD_REQUEST, code, message);
    }
}
