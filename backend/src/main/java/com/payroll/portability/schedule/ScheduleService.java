package com.payroll.portability.schedule;

import com.payroll.portability.authorization.AuthorizationService;
import com.payroll.portability.central.CentralClient;
import com.payroll.portability.central.dto.CentralInstallment;
import com.payroll.portability.common.BeneficiaryIds;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ScheduleService {

    private final AuthorizationService authorizationService;
    private final CentralClient centralClient;

    public ScheduleService(AuthorizationService authorizationService, CentralClient centralClient) {
        this.authorizationService = authorizationService;
        this.centralClient = centralClient;
    }

    /**
     * Returns the future discount schedule of an authorized beneficiary, ordered by discount date.
     * The Central does not check the opt-in, so this platform enforces it before querying.
     */
    public List<Installment> getSchedule(String rawBeneficiaryId) {
        String beneficiaryId = BeneficiaryIds.normalize(rawBeneficiaryId);
        authorizationService.requireAuthorization(beneficiaryId);

        return centralClient.getSchedule(beneficiaryId).stream()
                .map(ScheduleService::toInstallment)
                .sorted(Comparator.comparing(Installment::discountDate,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private static Installment toInstallment(CentralInstallment central) {
        return new Installment(
                central.parcelaId(),
                central.convenioId(),
                central.valor(),
                central.dataDesconto(),
                InstallmentStatus.fromCentral(central.status()));
    }
}
