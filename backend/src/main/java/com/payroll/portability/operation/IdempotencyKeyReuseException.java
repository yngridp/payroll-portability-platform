package com.payroll.portability.operation;

/**
 * The idempotency key was already used for a request with different data.
 */
public class IdempotencyKeyReuseException extends RuntimeException {

    public IdempotencyKeyReuseException() {
        super("This Idempotency-Key was already used for a different portability request. "
                + "Generate a new key for a new request.");
    }
}
