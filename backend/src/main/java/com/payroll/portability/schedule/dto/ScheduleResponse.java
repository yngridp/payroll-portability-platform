package com.payroll.portability.schedule.dto;

import com.payroll.portability.schedule.BeneficiarySchedule;
import com.payroll.portability.schedule.Installment;
import com.payroll.portability.schedule.InstallmentStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ScheduleResponse(String beneficiaryId, List<InstallmentResponse> installments) {

    public static ScheduleResponse from(BeneficiarySchedule schedule) {
        return new ScheduleResponse(
                schedule.beneficiaryId(),
                schedule.installments().stream()
                        .map(installment -> InstallmentResponse.from(installment, schedule.isAvailable(installment)))
                        .toList());
    }

    public record InstallmentResponse(
            String installmentId,
            String agreementId,
            BigDecimal amount,
            LocalDate discountDate,
            InstallmentStatus status,
            boolean availableForPortability) {

        static InstallmentResponse from(Installment installment, boolean availableForPortability) {
            return new InstallmentResponse(
                    installment.installmentId(),
                    installment.agreementId(),
                    installment.amount(),
                    installment.discountDate(),
                    installment.status(),
                    availableForPortability);
        }
    }
}
