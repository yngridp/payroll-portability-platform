package com.payroll.portability.operation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.payroll.portability.authorization.AuthorizationService;
import com.payroll.portability.authorization.BeneficiaryAuthorization;
import com.payroll.portability.central.CentralClient;
import com.payroll.portability.central.CentralIntegrationException;
import com.payroll.portability.central.CentralUnavailableException;
import com.payroll.portability.schedule.BeneficiarySchedule;
import com.payroll.portability.schedule.Installment;
import com.payroll.portability.schedule.InstallmentStatus;
import com.payroll.portability.schedule.ScheduleService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.support.TransactionOperations;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PortabilityServiceTest {

    private static final String KEY = "key-1";
    private static final DestinationAccount ACCOUNT = new DestinationAccount("001", "1234", "12345-6");
    private static final Installment P001 = new Installment(
            "P001", "CONV01", new BigDecimal("150.00"), LocalDate.of(2026, 1, 10), InstallmentStatus.OPEN);
    private static final Installment P002 = new Installment(
            "P002", "CONV01", new BigDecimal("150.00"), LocalDate.of(2026, 2, 10), InstallmentStatus.OPEN);

    @Mock
    private PortabilityOperationRepository repository;

    @Mock
    private ScheduleService scheduleService;

    @Mock
    private AuthorizationService authorizationService;

    @Mock
    private CentralClient centralClient;

    private PortabilityService service;

    @BeforeEach
    void setUp() {
        // Runs the reservation callback directly: transactions and row locks are a database concern.
        service = new PortabilityService(repository, scheduleService, authorizationService, centralClient,
                TransactionOperations.withoutTransaction());
        when(authorizationService.lockAuthorization("BEN001"))
                .thenReturn(BeneficiaryAuthorization.create("BEN001", "auth-1"));
        when(repository.findByIdempotencyKey(KEY)).thenReturn(Optional.empty());
        when(repository.findInstallmentIds(anyString(), any())).thenReturn(List.of());
        when(repository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(scheduleService.getSchedule("BEN001"))
                .thenReturn(new BeneficiarySchedule("BEN001", List.of(P001, P002), Set.of()));
    }

    @Test
    void createsOperationAndSubmitsOnlyTheBeneficiaryToCentral() {
        when(centralClient.submitPortability("BEN001")).thenReturn("proto-1");

        var result = service.requestPortability(KEY, request("P002", "P001"));

        assertThat(result.created()).isTrue();
        PortabilityOperation operation = result.operation();
        assertThat(operation.getStatus()).isEqualTo(OperationStatus.PENDING);
        assertThat(operation.getProtocol()).isEqualTo("proto-1");
        assertThat(operation.getIdempotencyKey()).isEqualTo(KEY);
        assertThat(operation.getDestinationAccount()).isEqualTo(ACCOUNT);
        // values come from the Central schedule, not from the client
        assertThat(operation.getInstallments()).extracting(OperationInstallment::installmentId)
                .containsExactly("P001", "P002");
        assertThat(operation.getTotalAmount()).isEqualByComparingTo("300.00");
        verify(centralClient, times(1)).submitPortability("BEN001");
    }

    @Test
    void sameKeyAndSameDataReturnsExistingOperationWithoutCallingCentral() {
        PortabilityOperation existing = storedOperation(request("P001"));
        when(repository.findByIdempotencyKey(KEY)).thenReturn(Optional.of(existing));

        var result = service.requestPortability(KEY, request("P001"));

        assertThat(result.created()).isFalse();
        assertThat(result.operation()).isSameAs(existing);
        verifyNoInteractions(centralClient, scheduleService);
    }

    @Test
    void sameKeyWithDifferentDataIsRejected() {
        when(repository.findByIdempotencyKey(KEY)).thenReturn(Optional.of(storedOperation(request("P001"))));

        assertThatThrownBy(() -> service.requestPortability(KEY, request("P001", "P002")))
                .isInstanceOf(IdempotencyKeyReuseException.class);
        verifyNoInteractions(centralClient);
    }

    @Test
    void installmentOutsideBeneficiaryScheduleIsRejected() {
        assertThatThrownBy(() -> service.requestPortability(KEY, request("P010")))
                .isInstanceOfSatisfying(InstallmentsNotEligibleException.class,
                        ex -> assertThat(ex.getInstallmentIds()).containsExactly("P010"));
        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(centralClient);
    }

    @Test
    void installmentNotOpenIsRejected() {
        Installment closed = new Installment(
                "P003", "CONV01", new BigDecimal("150.00"), LocalDate.of(2026, 3, 10), InstallmentStatus.UNKNOWN);
        when(scheduleService.getSchedule("BEN001"))
                .thenReturn(new BeneficiarySchedule("BEN001", List.of(P001, closed), Set.of()));

        assertThatThrownBy(() -> service.requestPortability(KEY, request("P003")))
                .isInstanceOf(InstallmentsNotEligibleException.class);
        verifyNoInteractions(centralClient);
    }

    @Test
    void installmentAlreadyReservedIsRejected() {
        when(scheduleService.getSchedule("BEN001"))
                .thenReturn(new BeneficiarySchedule("BEN001", List.of(P001, P002), Set.of("P001")));

        assertThatThrownBy(() -> service.requestPortability(KEY, request("P001")))
                .isInstanceOf(InstallmentsNotEligibleException.class);
        verifyNoInteractions(centralClient);
    }

    @Test
    void installmentReservedByConcurrentRequestIsRejectedInsideTheLock() {
        // schedule was read before another request reserved P001; the check under lock catches it
        when(repository.findInstallmentIds("BEN001", OperationStatus.RESERVING_INSTALLMENTS))
                .thenReturn(List.of("P001"));

        assertThatThrownBy(() -> service.requestPortability(KEY, request("P001")))
                .isInstanceOfSatisfying(InstallmentsNotEligibleException.class,
                        ex -> assertThat(ex.getInstallmentIds()).containsExactly("P001"));
        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(centralClient);
    }

    @Test
    void concurrentRequestWithSameKeyGetsTheFirstOperation() {
        PortabilityOperation first = storedOperation(request("P001"));
        // not found before the lock, found once the first request committed
        when(repository.findByIdempotencyKey(KEY)).thenReturn(Optional.empty(), Optional.of(first));

        var result = service.requestPortability(KEY, request("P001"));

        assertThat(result.created()).isFalse();
        assertThat(result.operation()).isSameAs(first);
        verifyNoInteractions(centralClient);
    }

    @Test
    void centralUnavailableMarksOperationFailed() {
        when(centralClient.submitPortability("BEN001"))
                .thenThrow(new CentralUnavailableException("503", null));

        assertThatThrownBy(() -> service.requestPortability(KEY, request("P001")))
                .isInstanceOfSatisfying(PortabilitySubmissionException.class, ex -> {
                    assertThat(ex.getOperation().getStatus()).isEqualTo(OperationStatus.FAILED);
                    assertThat(ex.getOperation().getFailureReason())
                            .isEqualTo(PortabilityService.CENTRAL_UNAVAILABLE_REASON);
                });
    }

    @Test
    void centralTimeoutMarksOperationUncertain() {
        when(centralClient.submitPortability("BEN001"))
                .thenThrow(new CentralUnavailableException("timeout", null, true));

        assertThatThrownBy(() -> service.requestPortability(KEY, request("P001")))
                .isInstanceOfSatisfying(PortabilitySubmissionException.class, ex -> {
                    assertThat(ex.getOperation().getStatus()).isEqualTo(OperationStatus.UNCERTAIN);
                    assertThat(ex.getOperation().getFailureReason())
                            .isEqualTo(PortabilityService.CENTRAL_NO_ANSWER_REASON);
                });
    }

    @Test
    void unexpectedCentralResponseMarksOperationUncertain() {
        when(centralClient.submitPortability("BEN001"))
                .thenThrow(new CentralIntegrationException("no protocol"));

        assertThatThrownBy(() -> service.requestPortability(KEY, request("P001")))
                .isInstanceOfSatisfying(PortabilitySubmissionException.class, ex -> {
                    assertThat(ex.getOperation().getStatus()).isEqualTo(OperationStatus.UNCERTAIN);
                    assertThat(ex.getOperation().getFailureReason())
                            .isEqualTo(PortabilityService.CENTRAL_UNEXPECTED_REASON);
                });
    }

    @Test
    void connectionNeverEstablishedMarksOperationFailedNotUncertain() {
        when(centralClient.submitPortability("BEN001"))
                .thenThrow(new CentralUnavailableException("refused", null, false));

        assertThatThrownBy(() -> service.requestPortability(KEY, request("P001")))
                .isInstanceOfSatisfying(PortabilitySubmissionException.class,
                        ex -> assertThat(ex.getOperation().getStatus()).isEqualTo(OperationStatus.FAILED));
    }

    @Test
    void uncertainAndFailedOperationsReserveInstallmentsDifferently() {
        assertThat(OperationStatus.RESERVING_INSTALLMENTS).contains(OperationStatus.UNCERTAIN);
        assertThat(OperationStatus.RESERVING_INSTALLMENTS).doesNotContain(OperationStatus.FAILED);
    }

    @Test
    void newKeyCannotReuseInstallmentsOfAnUncertainOperation() {
        // the reservation query returns the installments of the UNCERTAIN operation (status is in the reserving set)
        when(repository.findInstallmentIds("BEN001", OperationStatus.RESERVING_INSTALLMENTS))
                .thenReturn(List.of("P001"));

        assertThatThrownBy(() -> service.requestPortability("new-key", request("P001")))
                .isInstanceOf(InstallmentsNotEligibleException.class);
        verifyNoInteractions(centralClient);
    }

    @Test
    void sameKeyAfterUncertainOutcomeReturnsTheOperationWithoutResubmitting() {
        PortabilityOperation uncertain = storedOperation(request("P001"));
        uncertain.markUncertain(PortabilityService.CENTRAL_NO_ANSWER_REASON);
        when(repository.findByIdempotencyKey(KEY)).thenReturn(Optional.of(uncertain));

        var result = service.requestPortability(KEY, request("P001"));

        assertThat(result.created()).isFalse();
        assertThat(result.operation().getStatus()).isEqualTo(OperationStatus.UNCERTAIN);
        verifyNoInteractions(centralClient);
    }

    @Test
    void retryWithSameKeyAfterFailureDoesNotResubmit() {
        PortabilityOperation failed = storedOperation(request("P001"));
        failed.markFailed(PortabilityService.CENTRAL_UNAVAILABLE_REASON);
        when(repository.findByIdempotencyKey(KEY)).thenReturn(Optional.of(failed));

        var result = service.requestPortability(KEY, request("P001"));

        assertThat(result.created()).isFalse();
        assertThat(result.operation().getStatus()).isEqualTo(OperationStatus.FAILED);
        verifyNoInteractions(centralClient);
    }

    private static PortabilityRequest request(String... installmentIds) {
        return PortabilityRequest.of("BEN001", List.of(installmentIds), ACCOUNT);
    }

    private static PortabilityOperation storedOperation(PortabilityRequest request) {
        return PortabilityOperation.request(KEY, request.fingerprint(), "BEN001", ACCOUNT, List.of(
                new OperationInstallment("P001", "CONV01", new BigDecimal("150.00"), LocalDate.of(2026, 1, 10))));
    }
}
