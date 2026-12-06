package com.payroll.portability.schedule;

/**
 * Installment status. The simulator only returns "ABERTA" (open); any other value is kept as
 * {@link #UNKNOWN} so the installment is shown but cannot be selected for portability.
 */
public enum InstallmentStatus {
    OPEN,
    UNKNOWN;

    public static InstallmentStatus fromCentral(String centralStatus) {
        return "ABERTA".equalsIgnoreCase(centralStatus) ? OPEN : UNKNOWN;
    }
}
