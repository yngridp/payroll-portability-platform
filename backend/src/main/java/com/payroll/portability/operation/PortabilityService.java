package com.payroll.portability.operation;

import com.payroll.portability.authorization.AuthorizationService;
import com.payroll.portability.central.CentralClient;
import com.payroll.portability.central.CentralIntegrationException;
import com.payroll.portability.central.CentralUnavailableException;
import com.payroll.portability.schedule.BeneficiarySchedule;
import com.payroll.portability.schedule.ScheduleService;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Requests the portability of installments, guaranteeing that one client intent (Idempotency-Key)
 * results in at most one operation and at most one call to the Central.
 */
@Service
public class PortabilityService {

    static final String CENTRAL_UNAVAILABLE_REASON =
            "The Central de Convênios was unavailable and did not accept the request. No portability was registered.";
    static final String CENTRAL_NO_ANSWER_REASON =
            "The Central de Convênios did not answer the request (timeout or lost connection). "
                    + "It may or may not have been registered there.";
    static final String CENTRAL_UNEXPECTED_REASON =
            "The Central de Convênios returned an unexpected response. The result of the request is uncertain.";

    private static final Logger log = LoggerFactory.getLogger(PortabilityService.class);

    private final PortabilityOperationRepository repository;
    private final ScheduleService scheduleService;
    private final AuthorizationService authorizationService;
    private final CentralClient centralClient;
    private final TransactionOperations transactions;

    public PortabilityService(PortabilityOperationRepository repository, ScheduleService scheduleService,
                              AuthorizationService authorizationService, CentralClient centralClient,
                              TransactionOperations transactions) {
        this.repository = repository;
        this.scheduleService = scheduleService;
        this.authorizationService = authorizationService;
        this.centralClient = centralClient;
        this.transactions = transactions;
    }

    public SubmissionResult requestPortability(String idempotencyKey, PortabilityRequest rawRequest) {
        PortabilityRequest request = PortabilityRequest.of(
                rawRequest.beneficiaryId(), rawRequest.installmentIds(), rawRequest.destinationAccount());
        String fingerprint = request.fingerprint();

        // 1. Same key seen before: answer with the stored operation, never call the Central again.
        Optional<PortabilityOperation> existing = repository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return replay(existing.get(), fingerprint);
        }

        // 2. Validate against the Central schedule; the client selection is never trusted.
        BeneficiarySchedule schedule = scheduleService.getSchedule(request.beneficiaryId());
        List<OperationInstallment> installments = selectEligible(schedule, request.installmentIds());

        // 3. Store the operation before calling the Central (insert-first).
        Reservation reservation;
        try {
            reservation = transactions.execute(status -> reserve(idempotencyKey, fingerprint, request, installments));
        } catch (DataIntegrityViolationException ex) {
            // Safety net: the unique constraint on idempotency_key rejected a concurrent duplicate.
            return repository.findByIdempotencyKey(idempotencyKey)
                    .map(operation -> replay(operation, fingerprint))
                    .orElseThrow(() -> ex);
        }
        if (!reservation.created()) {
            return replay(reservation.operation(), fingerprint);
        }

        // 4. Submit to the Central exactly once for this key.
        return submit(reservation.operation());
    }

    private SubmissionResult replay(PortabilityOperation operation, String fingerprint) {
        if (!operation.matchesFingerprint(fingerprint)) {
            throw new IdempotencyKeyReuseException();
        }
        return new SubmissionResult(operation, false);
    }

    private static List<OperationInstallment> selectEligible(BeneficiarySchedule schedule, List<String> installmentIds) {
        List<String> notEligible = new ArrayList<>();
        List<OperationInstallment> selected = new ArrayList<>();
        for (String installmentId : installmentIds) {
            schedule.find(installmentId)
                    .filter(schedule::isAvailable)
                    .ifPresentOrElse(
                            installment -> selected.add(new OperationInstallment(
                                    installment.installmentId(), installment.agreementId(),
                                    installment.amount(), installment.discountDate())),
                            () -> notEligible.add(installmentId));
        }
        if (!notEligible.isEmpty()) {
            throw new InstallmentsNotEligibleException(notEligible);
        }
        return selected;
    }

    /**
     * Runs in a transaction holding a lock on the beneficiary authorization, so concurrent requests of the
     * same beneficiary are serialized: the second one sees the first one's key and reserved installments.
     */
    private Reservation reserve(String idempotencyKey, String fingerprint, PortabilityRequest request,
                                List<OperationInstallment> installments) {
        authorizationService.lockAuthorization(request.beneficiaryId());

        Optional<PortabilityOperation> sameKey = repository.findByIdempotencyKey(idempotencyKey);
        if (sameKey.isPresent()) {
            return new Reservation(sameKey.get(), false);
        }

        List<String> alreadyReserved = repository.findInstallmentIds(
                        request.beneficiaryId(), OperationStatus.RESERVING_INSTALLMENTS).stream()
                .filter(request.installmentIds()::contains)
                .toList();
        if (!alreadyReserved.isEmpty()) {
            throw new InstallmentsNotEligibleException(alreadyReserved);
        }

        PortabilityOperation operation = PortabilityOperation.request(
                idempotencyKey, fingerprint, request.beneficiaryId(), request.destinationAccount(), installments);
        return new Reservation(repository.saveAndFlush(operation), true);
    }

    private SubmissionResult submit(PortabilityOperation operation) {
        try {
            String protocol = centralClient.submitPortability(operation.getBeneficiaryId());
            operation.markPending(protocol);
            return new SubmissionResult(repository.save(operation), true);
        } catch (CentralUnavailableException ex) {
            // A timeout means the Central may have processed the request: the outcome is uncertain.
            throw ex.isOutcomeUncertain()
                    ? fail(operation, CENTRAL_NO_ANSWER_REASON, true, ex)
                    : fail(operation, CENTRAL_UNAVAILABLE_REASON, false, ex);
        } catch (CentralIntegrationException ex) {
            throw fail(operation, CENTRAL_UNEXPECTED_REASON, true, ex);
        }
    }

    /**
     * Closes the submission without retrying it: the Central has no idempotency of its own, so a retry
     * could duplicate the operation there. FAILED means the Central certainly did not register it (a new
     * attempt with a new Idempotency-Key is safe); UNCERTAIN means it may have, so the installments stay
     * reserved and no new attempt is allowed.
     */
    private PortabilitySubmissionException fail(PortabilityOperation operation, String reason, boolean uncertain,
                                                RuntimeException cause) {
        log.warn("Portability operation {} not confirmed by the Central (uncertain={}): {}",
                operation.getId(), uncertain, reason);
        if (uncertain) {
            operation.markUncertain(reason);
        } else {
            operation.markFailed(reason);
        }
        return new PortabilitySubmissionException(repository.save(operation), cause);
    }

    private record Reservation(PortabilityOperation operation, boolean created) {
    }

    public record SubmissionResult(PortabilityOperation operation, boolean created) {
    }
}
