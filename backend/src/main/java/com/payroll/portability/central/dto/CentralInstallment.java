package com.payroll.portability.central.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One installment of {@code GET /beneficiarios/{id}/agenda}, using the Central's field names.
 */
public record CentralInstallment(
        String parcelaId,
        String convenioId,
        BigDecimal valor,
        LocalDate dataDesconto,
        String status) {
}
