package com.splitpay.expense.exception;

/** L'utilisateur connecte n'est pas membre du groupe : HTTP 403. */
public class GroupAccessException extends RuntimeException {
    public GroupAccessException(String message) {
        super(message);
    }
}
