package com.payroll.portability.central;

/**
 * The Central answered, but with a response that does not match the expected contract
 * (unexpected 4xx status or an invalid body).
 */
public class CentralIntegrationException extends RuntimeException {

    public CentralIntegrationException(String message) {
        super(message);
    }

    public CentralIntegrationException(String message, Throwable cause) {
        super(message, cause);
    }
}
