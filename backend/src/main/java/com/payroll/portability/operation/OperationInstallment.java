package com.payroll.portability.operation;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Installment included in a portability operation, copied from the Central schedule at request time.
 */
@Embeddable
public record OperationInstallment(
        @Column(name = "installment_id", nullable = false, length = 50) String installmentId,
        @Column(name = "agreement_id", nullable = false, length = 50) String agreementId,
        @Column(name = "amount", nullable = false, precision = 12, scale = 2) BigDecimal amount,
        @Column(name = "discount_date", nullable = false) LocalDate discountDate) {
}
