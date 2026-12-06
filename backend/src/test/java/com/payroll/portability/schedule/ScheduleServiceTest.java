package com.payroll.portability.schedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.payroll.portability.authorization.AuthorizationService;
import com.payroll.portability.authorization.BeneficiaryAuthorization;
import com.payroll.portability.authorization.BeneficiaryNotAuthorizedException;
import com.payroll.portability.central.CentralClient;
import com.payroll.portability.central.dto.CentralInstallment;
import com.payroll.portability.operation.OperationStatus;
import com.payroll.portability.operation.PortabilityOperationRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ScheduleServiceTest {

    @Mock
    private AuthorizationService authorizationService;

    @Mock
    private CentralClient centralClient;

    @Mock
    private PortabilityOperationRepository operationRepository;

    @InjectMocks
    private ScheduleService service;

    @Test
    void mapsCentralInstallmentsOrderedByDiscountDate() {
        authorize("BEN001");
        when(centralClient.getSchedule("BEN001")).thenReturn(List.of(
                new CentralInstallment("P002", "CONV01", new BigDecimal("150.00"), LocalDate.of(2026, 2, 10), "ABERTA"),
                new CentralInstallment("P001", "CONV01", new BigDecimal("150.00"), LocalDate.of(2026, 1, 10), "QUITADA")));
        when(operationRepository.findInstallmentIds("BEN001", OperationStatus.RESERVING_INSTALLMENTS))
                .thenReturn(List.of());

        BeneficiarySchedule schedule = service.getSchedule(" ben001 ");

        assertThat(schedule.beneficiaryId()).isEqualTo("BEN001");
        assertThat(schedule.installments()).extracting(Installment::installmentId).containsExactly("P001", "P002");
        assertThat(schedule.installments().get(1)).isEqualTo(new Installment(
                "P002", "CONV01", new BigDecimal("150.00"), LocalDate.of(2026, 2, 10), InstallmentStatus.OPEN));
    }

    @Test
    void installmentIsAvailableOnlyWhenOpenAndNotReserved() {
        authorize("BEN001");
        when(centralClient.getSchedule("BEN001")).thenReturn(List.of(
                new CentralInstallment("P001", "CONV01", new BigDecimal("150.00"), LocalDate.of(2026, 1, 10), "ABERTA"),
                new CentralInstallment("P002", "CONV01", new BigDecimal("150.00"), LocalDate.of(2026, 2, 10), "ABERTA"),
                new CentralInstallment("P003", "CONV01", new BigDecimal("150.00"), LocalDate.of(2026, 3, 10), "QUITADA")));
        when(operationRepository.findInstallmentIds("BEN001", OperationStatus.RESERVING_INSTALLMENTS))
                .thenReturn(List.of("P002"));

        BeneficiarySchedule schedule = service.getSchedule("BEN001");

        assertThat(schedule.installments()).extracting(schedule::isAvailable).containsExactly(true, false, false);
    }

    @Test
    void rejectsBeneficiaryWithoutAuthorizationWithoutCallingCentral() {
        when(authorizationService.requireAuthorization("BEN001"))
                .thenThrow(new BeneficiaryNotAuthorizedException("BEN001"));

        assertThatThrownBy(() -> service.getSchedule("BEN001"))
                .isInstanceOf(BeneficiaryNotAuthorizedException.class);
        verifyNoInteractions(centralClient);
    }

    @Test
    void returnsEmptyScheduleWhenCentralHasNoInstallments() {
        authorize("BEN_ERRO");
        when(centralClient.getSchedule("BEN_ERRO")).thenReturn(List.of());

        assertThat(service.getSchedule("BEN_ERRO").installments()).isEmpty();
    }

    private void authorize(String beneficiaryId) {
        when(authorizationService.requireAuthorization(beneficiaryId))
                .thenReturn(BeneficiaryAuthorization.create(beneficiaryId, "auth-1"));
    }
}
