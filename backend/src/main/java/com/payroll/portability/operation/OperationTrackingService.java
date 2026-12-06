package com.payroll.portability.operation;

import com.payroll.portability.central.CentralClient;
import com.payroll.portability.central.CentralIntegrationException;
import com.payroll.portability.central.CentralUnavailableException;
import com.payroll.portability.central.PortabilityStatusResult;
import com.payroll.portability.common.BeneficiaryIds;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Returns an operation, first asking the Central for its outcome while it is PENDING.
 * <p>
 * The status is synchronized on demand (when the client reads it) instead of by a background job: it keeps
 * the application simple and the Central is only queried while someone is waiting for the answer.
 */
@Service
public class OperationTrackingService {

    static final String UNKNOWN_PROTOCOL_REASON =
            "The Central de Convênios no longer recognizes the protocol of this operation, so its outcome is "
                    + "unknown. The installments stay reserved; confirm the result with the Central.";

    private static final Logger log = LoggerFactory.getLogger(OperationTrackingService.class);

    private final PortabilityOperationRepository repository;
    private final CentralClient centralClient;

    public OperationTrackingService(PortabilityOperationRepository repository, CentralClient centralClient) {
        this.repository = repository;
        this.centralClient = centralClient;
    }

    public PortabilityOperation getOperation(UUID id) {
        PortabilityOperation operation = repository.findById(id).orElseThrow(() -> new OperationNotFoundException(id));
        if (operation.getStatus() != OperationStatus.PENDING) {
            return operation; // final or not yet submitted: nothing to ask the Central
        }
        return synchronize(operation);
    }

    /**
     * Read-only: lists the beneficiary's operations as stored, newest first. It does not ask the Central
     * and never creates or changes anything, so it is safe to call whenever the screen is loaded; the status
     * of a PENDING operation is refreshed by {@link #getOperation(UUID)}.
     */
    public List<PortabilityOperation> listByBeneficiary(String rawBeneficiaryId) {
        return repository.findTop20ByBeneficiaryIdOrderByCreatedAtDesc(BeneficiaryIds.normalize(rawBeneficiaryId));
    }

    private PortabilityOperation synchronize(PortabilityOperation operation) {
        PortabilityStatusResult result;
        try {
            result = centralClient.getPortabilityStatus(operation.getProtocol());
        } catch (CentralUnavailableException | CentralIntegrationException ex) {
            // Reading the status must not fail because the Central is down: show the last known state.
            log.warn("Could not check operation {} at the Central: {}", operation.getId(), ex.getMessage());
            return operation;
        }

        switch (result.outcome()) {
            case PENDING -> {
                return operation;
            }
            case CONFIRMED -> operation.markConfirmed();
            case REJECTED -> operation.markRejected(result.rejectionReason());
            case UNKNOWN_PROTOCOL -> {
                log.warn("Central does not recognize protocol {} of operation {}", operation.getProtocol(),
                        operation.getId());
                operation.markUncertain(UNKNOWN_PROTOCOL_REASON);
            }
        }
        return repository.save(operation);
    }
}
