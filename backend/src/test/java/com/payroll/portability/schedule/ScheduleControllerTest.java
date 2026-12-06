package com.payroll.portability.schedule;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.payroll.portability.authorization.BeneficiaryNotAuthorizedException;
import com.payroll.portability.central.CentralUnavailableException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ScheduleController.class)
class ScheduleControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ScheduleService scheduleService;

    @Test
    void returnsScheduleWithAvailability() throws Exception {
        when(scheduleService.getSchedule("BEN001")).thenReturn(schedule(Set.of(), new Installment(
                "P001", "CONV01", new BigDecimal("150.00"), LocalDate.of(2026, 1, 10), InstallmentStatus.OPEN)));

        mockMvc.perform(get("/api/beneficiaries/BEN001/schedule"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.beneficiaryId").value("BEN001"))
                .andExpect(jsonPath("$.installments[0].installmentId").value("P001"))
                .andExpect(jsonPath("$.installments[0].amount").value(150.00))
                .andExpect(jsonPath("$.installments[0].discountDate").value("2026-01-10"))
                .andExpect(jsonPath("$.installments[0].status").value("OPEN"))
                .andExpect(jsonPath("$.installments[0].availableForPortability").value(true));
    }

    @Test
    void unknownStatusIsNotAvailableForPortability() throws Exception {
        when(scheduleService.getSchedule("BEN001")).thenReturn(schedule(Set.of(), new Installment(
                "P003", "CONV01", new BigDecimal("99.90"), LocalDate.of(2026, 3, 10), InstallmentStatus.UNKNOWN)));

        mockMvc.perform(get("/api/beneficiaries/BEN001/schedule"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.installments[0].status").value("UNKNOWN"))
                .andExpect(jsonPath("$.installments[0].availableForPortability").value(false));
    }

    @Test
    void reservedInstallmentIsNotAvailableForPortability() throws Exception {
        when(scheduleService.getSchedule("BEN001")).thenReturn(schedule(Set.of("P001"), new Installment(
                "P001", "CONV01", new BigDecimal("150.00"), LocalDate.of(2026, 1, 10), InstallmentStatus.OPEN)));

        mockMvc.perform(get("/api/beneficiaries/BEN001/schedule"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.installments[0].status").value("OPEN"))
                .andExpect(jsonPath("$.installments[0].availableForPortability").value(false));
    }

    @Test
    void returns422WhenBeneficiaryIsNotAuthorized() throws Exception {
        when(scheduleService.getSchedule("BEN001")).thenThrow(new BeneficiaryNotAuthorizedException("BEN001"));

        mockMvc.perform(get("/api/beneficiaries/BEN001/schedule"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Beneficiary not authorized"));
    }

    @Test
    void returns503WhenCentralIsUnavailable() throws Exception {
        when(scheduleService.getSchedule("BEN001")).thenThrow(new CentralUnavailableException("down", null));

        mockMvc.perform(get("/api/beneficiaries/BEN001/schedule"))
                .andExpect(status().isServiceUnavailable());
    }

    private static BeneficiarySchedule schedule(Set<String> reservedIds, Installment... installments) {
        return new BeneficiarySchedule("BEN001", List.of(installments), reservedIds);
    }
}
