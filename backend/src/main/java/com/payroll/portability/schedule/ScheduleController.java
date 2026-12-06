package com.payroll.portability.schedule;

import com.payroll.portability.common.BeneficiaryIds;
import com.payroll.portability.schedule.dto.ScheduleResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/beneficiaries/{beneficiaryId}/schedule")
public class ScheduleController {

    private final ScheduleService scheduleService;

    public ScheduleController(ScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @GetMapping
    public ScheduleResponse getSchedule(@PathVariable String beneficiaryId) {
        var installments = scheduleService.getSchedule(beneficiaryId);
        return ScheduleResponse.of(BeneficiaryIds.normalize(beneficiaryId), installments);
    }
}
