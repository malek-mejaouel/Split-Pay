package tn.esprit.splitpay.user.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** Base type for every business error mapped by the REST advice. */
@Getter
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }
}
