package com.payroll.portability.central;

/**
 * What the Central says about a protocol it gave us.
 *
 * @param rejectionReason only set when {@link Outcome#REJECTED}
 */
public record PortabilityStatusResult(Outcome outcome, String rejectionReason) {

    public enum Outcome {
        /** Still being processed (the Central answered 204). */
        PENDING,
        CONFIRMED,
        REJECTED,
        /**
         * The Central answered 404. We received this protocol from it, so the operation did exist: this means
         * the Central lost it (e.g. the simulator restarted), not that it failed. The real outcome is unknown.
         */
        UNKNOWN_PROTOCOL
    }

    static PortabilityStatusResult of(Outcome outcome) {
        return new PortabilityStatusResult(outcome, null);
    }
}
