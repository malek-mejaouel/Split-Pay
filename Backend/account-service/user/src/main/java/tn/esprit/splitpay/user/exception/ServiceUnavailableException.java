package tn.esprit.splitpay.user.exception;

import org.springframework.http.HttpStatus;

/** 503 - a downstream service is unreachable and no degraded answer is possible. */
public class ServiceUnavailableException extends ApiException {

    public ServiceUnavailableException(String message) {
        super(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE", message);
    }
}
