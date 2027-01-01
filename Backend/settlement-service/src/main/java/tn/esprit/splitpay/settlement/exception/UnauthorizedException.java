package tn.esprit.splitpay.settlement.exception;

/** 401: no caller identity (Keycloak JWT, or X-Dev-User in the dev profile). */
public class UnauthorizedException extends RuntimeException {
    public UnauthorizedException(String message) {
        super(message);
    }
}
