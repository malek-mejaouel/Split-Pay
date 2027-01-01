package tn.esprit.splitpay.recurring.client;

public class ExpenseClientException extends RuntimeException {
    public ExpenseClientException(String message) {
        super(message);
    }

    public ExpenseClientException(String message, Throwable cause) {
        super(message, cause);
    }
}
