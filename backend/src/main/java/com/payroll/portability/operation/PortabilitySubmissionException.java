package com.payroll.portability.operation;

/**
 * The operation was stored but could not be submitted to the Central; it is now FAILED.
 */
public class PortabilitySubmissionException extends RuntimeException {

    private final PortabilityOperation operation;

    public PortabilitySubmissionException(PortabilityOperation operation, RuntimeException cause) {
        super(operation.getFailureReason(), cause);
        this.operation = operation;
    }

    public PortabilityOperation getOperation() {
        return operation;
    }
}
