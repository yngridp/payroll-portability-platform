package com.payroll.portability.central;

/**
 * The Central could not be reached or did not answer properly (5xx, timeout, connection refused or lost).
 */
public class CentralUnavailableException extends RuntimeException {

    private final boolean outcomeUncertain;

    /** The Central certainly did not process the request (e.g. connection refused, explicit 503). */
    public CentralUnavailableException(String message, Throwable cause) {
        this(message, cause, false);
    }

    public CentralUnavailableException(String message, Throwable cause, boolean outcomeUncertain) {
        super(message, cause);
        this.outcomeUncertain = outcomeUncertain;
    }

    /**
     * True when the request may have reached the Central (read timeout, connection lost mid-request,
     * unexpected 5xx): it may or may not have processed it, so the outcome is unknown.
     * False only when there is proof that it did not (the connection was never established, or the
     * Central answered 503 "unavailable").
     */
    public boolean isOutcomeUncertain() {
        return outcomeUncertain;
    }
}
