package tn.esprit.splitpay.user.exception;

import org.springframework.http.HttpStatus;

/** 404 - the resource does not exist (or must not be revealed to the caller). */
public class ResourceNotFoundException extends ApiException {

    public ResourceNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }
}
