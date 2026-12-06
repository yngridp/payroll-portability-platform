package com.payroll.portability.schedule;

import com.payroll.portability.authorization.AuthorizationService;
import com.payroll.portability.central.CentralClient;
import com.payroll.portability.central.dto.CentralInstallment;
import com.payroll.portability.common.BeneficiaryIds;
import com.payroll.portability.operation.OperationStatus;
import com.payroll.portability.operation.PortabilityOperationRepository;
import java.util.Comparator;
import java.util.HashSet;
import org.springframework.stereotype.Service;

@Service
public class ScheduleService {

    private final AuthorizationService authorizationService;
    private final CentralClient centralClient;
    private final PortabilityOperationRepository operationRepository;

    public ScheduleService(AuthorizationService authorizationService, CentralClient centralClient,
                           PortabilityOperationRepository operationRepository) {
        this.authorizationService = authorizationService;
        this.centralClient = centralClient;
        this.operationRepository = operationRepository;
    }

    /**
     * Returns the future discount schedule of an authorized beneficiary, ordered by discount date.
     * The Central does not check the opt-in, so this platform enforces it before querying.
     */
    public BeneficiarySchedule getSchedule(String rawBeneficiaryId) {
        String beneficiaryId = BeneficiaryIds.normalize(rawBeneficiaryId);
        authorizationService.requireAuthorization(beneficiaryId);

        var installments = centralClient.getSchedule(beneficiaryId).stream()
                .map(ScheduleService::toInstallment)
                .sorted(Comparator.comparing(Installment::discountDate,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        // The Central does not change installment status after a portability, so reservations are tracked here.
        var reservedIds = new HashSet<>(operationRepository.findInstallmentIds(
                beneficiaryId, OperationStatus.RESERVING_INSTALLMENTS));

        return new BeneficiarySchedule(beneficiaryId, installments, reservedIds);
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
