package com.payroll.portability.operation;

import java.util.Set;

public enum OperationStatus {
    /** Stored locally, not yet accepted by the Central. */
    REQUESTED,
    /** Accepted by the Central (has a protocol), waiting for confirmation or rejection. */
    PENDING,
    CONFIRMED,
    REJECTED,
    /** The Central definitely did not register the request (e.g. it refused the connection). Never resubmitted automatically. */
    FAILED,
    /**
     * The Central may or may not have registered the request (timeout, lost connection, unreadable answer).
     * The installments stay reserved so a new attempt cannot create a duplicate there.
     * Status tracking (step 4) must use it too: a protocol the Central previously gave us that now answers
     * 404 (e.g. the simulator restarted) is an unknown outcome, never FAILED, and keeps the reservation.
     */
    UNCERTAIN;

    /** Statuses that keep the installments reserved, so they cannot be ported twice. */
    public static final Set<OperationStatus> RESERVING_INSTALLMENTS = Set.of(REQUESTED, PENDING, CONFIRMED, UNCERTAIN);
}
