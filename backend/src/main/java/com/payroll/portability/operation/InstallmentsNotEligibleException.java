package com.payroll.portability.operation;

import java.util.List;

/**
 * One or more selected installments cannot be ported: they do not belong to the beneficiary's
 * schedule, are not open, or are already part of another operation.
 */
public class InstallmentsNotEligibleException extends RuntimeException {

    private final List<String> installmentIds;

    public InstallmentsNotEligibleException(List<String> installmentIds) {
        super("Installments not eligible for portability: " + String.join(", ", installmentIds)
                + ". They may not belong to the beneficiary, not be open, or already be in another operation.");
        this.installmentIds = List.copyOf(installmentIds);
    }

    public List<String> getInstallmentIds() {
        return installmentIds;
    }
}
