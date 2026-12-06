package com.payroll.portability.central;

/**
 * The Central could not be reached or answered with a server error (5xx, timeout, connection refused).
 */
public class CentralUnavailableException extends RuntimeException {

    public CentralUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
