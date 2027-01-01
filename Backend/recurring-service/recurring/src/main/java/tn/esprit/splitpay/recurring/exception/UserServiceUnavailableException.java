package tn.esprit.splitpay.recurring.exception;

public class UserServiceUnavailableException extends RuntimeException {
    public UserServiceUnavailableException(Throwable cause) {
        super("Le service des utilisateurs est indisponible", cause);
    }
}
