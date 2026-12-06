package com.payroll.portability.schedule.dto;

import com.payroll.portability.schedule.Installment;
import com.payroll.portability.schedule.InstallmentStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ScheduleResponse(String beneficiaryId, List<InstallmentResponse> installments) {

    public static ScheduleResponse of(String beneficiaryId, List<Installment> installments) {
        return new ScheduleResponse(beneficiaryId, installments.stream().map(InstallmentResponse::from).toList());
    }

    public record InstallmentResponse(
            String installmentId,
            String agreementId,
            BigDecimal amount,
            LocalDate discountDate,
            InstallmentStatus status,
            boolean availableForPortability) {

        static InstallmentResponse from(Installment installment) {
            return new InstallmentResponse(
                    installment.installmentId(),
                    installment.agreementId(),
                    installment.amount(),
                    installment.discountDate(),
                    installment.status(),
                    installment.isOpen());
        }
    }
}
