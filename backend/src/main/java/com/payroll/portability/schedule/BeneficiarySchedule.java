package com.payroll.portability.schedule;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The beneficiary schedule from the Central, combined with the installments already reserved by
 * portability operations on this platform. It is the single place that decides eligibility.
 */
public record BeneficiarySchedule(String beneficiaryId, List<Installment> installments, Set<String> reservedIds) {

    public BeneficiarySchedule {
        installments = List.copyOf(installments);
        reservedIds = Set.copyOf(reservedIds);
    }

    /** An installment can be ported when it is open at the Central and not reserved by another operation. */
    public boolean isAvailable(Installment installment) {
        return installment.isOpen() && !reservedIds.contains(installment.installmentId());
    }

    public Optional<Installment> find(String installmentId) {
        return installments.stream()
                .filter(installment -> installment.installmentId().equals(installmentId))
                .findFirst();
    }
}
