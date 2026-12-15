package tn.esprit.splitpay.user.exception;

import org.springframework.http.HttpStatus;

/** 401 - no usable identity on the request. */
public class UnauthorizedException extends ApiException {

    public UnauthorizedException(String message) {
        super(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", message);
    }
}
