package tn.esprit.splitpay.user.exception;

import org.springframework.http.HttpStatus;

/** 409 - the request conflicts with the current state (duplicate, already pending, ...). */
public class ConflictException extends ApiException {

    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, "CONFLICT", message);
    }
}
