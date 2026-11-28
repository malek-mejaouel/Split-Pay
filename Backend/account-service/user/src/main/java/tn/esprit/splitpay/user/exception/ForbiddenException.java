package tn.esprit.splitpay.user.exception;

import org.springframework.http.HttpStatus;

/** 403 - authenticated but not allowed to touch this resource. */
public class ForbiddenException extends ApiException {

    public ForbiddenException(String message) {
        super(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }
}
