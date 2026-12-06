package com.payroll.portability.schedule;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A future payroll deduction installment of a beneficiary, as known by the Central.
 */
public record Installment(
        String installmentId,
        String agreementId,
        BigDecimal amount,
        LocalDate discountDate,
        InstallmentStatus status) {

    public boolean isOpen() {
        return status == InstallmentStatus.OPEN;
    }
}
