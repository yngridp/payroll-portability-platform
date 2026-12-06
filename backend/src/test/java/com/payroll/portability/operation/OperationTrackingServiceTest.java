package com.payroll.portability.operation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.payroll.portability.central.CentralClient;
import com.payroll.portability.central.CentralIntegrationException;
import com.payroll.portability.central.CentralUnavailableException;
import com.payroll.portability.central.PortabilityStatusResult;
import com.payroll.portability.central.PortabilityStatusResult.Outcome;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OperationTrackingServiceTest {

    private static final String PROTOCOL = "proto-1";

    @Mock
    private PortabilityOperationRepository repository;

    @Mock
    private CentralClient centralClient;

    private OperationTrackingService service;

    @BeforeEach
    void setUp() {
        service = new OperationTrackingService(repository, centralClient);
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void unknownOperationIsNotFound() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getOperation(id)).isInstanceOf(OperationNotFoundException.class);
    }

    @Test
    void stillProcessingKeepsOperationPending() {
        PortabilityOperation operation = pendingOperation();
        when(centralClient.getPortabilityStatus(PROTOCOL)).thenReturn(result(Outcome.PENDING, null));

        PortabilityOperation tracked = service.getOperation(operation.getId());

        assertThat(tracked.getStatus()).isEqualTo(OperationStatus.PENDING);
        verify(repository, never()).save(any());
    }

    @Test
    void confirmationMovesOperationToConfirmed() {
        PortabilityOperation operation = pendingOperation();
        when(centralClient.getPortabilityStatus(PROTOCOL)).thenReturn(result(Outcome.CONFIRMED, null));

        assertThat(service.getOperation(operation.getId()).getStatus()).isEqualTo(OperationStatus.CONFIRMED);
        verify(repository).save(operation);
    }

    @Test
    void rejectionMovesOperationToRejectedWithTheCentralReason() {
        PortabilityOperation operation = pendingOperation();
        when(centralClient.getPortabilityStatus(PROTOCOL))
                .thenReturn(result(Outcome.REJECTED, "Beneficiário atingiu o limite de margem consignável"));

        PortabilityOperation tracked = service.getOperation(operation.getId());

        assertThat(tracked.getStatus()).isEqualTo(OperationStatus.REJECTED);
        assertThat(tracked.getFailureReason()).isEqualTo("Beneficiário atingiu o limite de margem consignável");
        assertThat(OperationStatus.RESERVING_INSTALLMENTS).doesNotContain(OperationStatus.REJECTED);
    }

    @Test
    void unknownProtocolBecomesUncertainAndKeepsInstallmentsReserved() {
        PortabilityOperation operation = pendingOperation();
        when(centralClient.getPortabilityStatus(PROTOCOL)).thenReturn(result(Outcome.UNKNOWN_PROTOCOL, null));

        PortabilityOperation tracked = service.getOperation(operation.getId());

        // never FAILED: the Central lost the protocol, it did not tell us the operation failed
        assertThat(tracked.getStatus()).isEqualTo(OperationStatus.UNCERTAIN);
        assertThat(tracked.getFailureReason()).isEqualTo(OperationTrackingService.UNKNOWN_PROTOCOL_REASON);
        assertThat(OperationStatus.RESERVING_INSTALLMENTS).contains(tracked.getStatus());
    }

    @Test
    void centralUnavailableReturnsTheLastKnownState() {
        PortabilityOperation operation = pendingOperation();
        when(centralClient.getPortabilityStatus(PROTOCOL)).thenThrow(new CentralUnavailableException("down", null));

        assertThat(service.getOperation(operation.getId()).getStatus()).isEqualTo(OperationStatus.PENDING);
        verify(repository, never()).save(any());
    }

    @Test
    void unexpectedCentralAnswerReturnsTheLastKnownState() {
        PortabilityOperation operation = pendingOperation();
        when(centralClient.getPortabilityStatus(PROTOCOL)).thenThrow(new CentralIntegrationException("bad"));

        assertThat(service.getOperation(operation.getId()).getStatus()).isEqualTo(OperationStatus.PENDING);
    }

    @Test
    void listsOperationsOfTheNormalizedBeneficiaryWithoutCallingTheCentral() {
        PortabilityOperation newest = pendingOperation();
        PortabilityOperation older = operationWithStatus(OperationStatus.UNCERTAIN);
        when(repository.findTop20ByBeneficiaryIdOrderByCreatedAtDesc("BEN001")).thenReturn(List.of(newest, older));

        List<PortabilityOperation> operations = service.listByBeneficiary("  ben001 ");

        assertThat(operations).containsExactly(newest, older);
        // read-only: PENDING operations are not synchronized and nothing is written
        assertThat(operations.get(0).getStatus()).isEqualTo(OperationStatus.PENDING);
        verifyNoInteractions(centralClient);
        verify(repository, never()).save(any());
    }

    @Test
    void listIsEmptyWhenTheBeneficiaryHasNoOperations() {
        when(repository.findTop20ByBeneficiaryIdOrderByCreatedAtDesc("BEN009")).thenReturn(List.of());

        assertThat(service.listByBeneficiary("BEN009")).isEmpty();
    }

    @Test
    void operationsThatAreNotPendingAreNotCheckedAtTheCentral() {
        for (OperationStatus status : List.of(OperationStatus.CONFIRMED, OperationStatus.REJECTED,
                OperationStatus.FAILED, OperationStatus.UNCERTAIN, OperationStatus.REQUESTED)) {
            PortabilityOperation operation = operationWithStatus(status);
            when(repository.findById(operation.getId())).thenReturn(Optional.of(operation));

            assertThat(service.getOperation(operation.getId()).getStatus()).isEqualTo(status);
        }
        verifyNoInteractions(centralClient);
    }

    private PortabilityOperation pendingOperation() {
        PortabilityOperation operation = newOperation();
        operation.markPending(PROTOCOL);
        when(repository.findById(operation.getId())).thenReturn(Optional.of(operation));
        return operation;
    }

    private static PortabilityOperation operationWithStatus(OperationStatus status) {
        PortabilityOperation operation = newOperation();
        switch (status) {
            case CONFIRMED -> {
                operation.markPending(PROTOCOL);
                operation.markConfirmed();
            }
            case REJECTED -> {
                operation.markPending(PROTOCOL);
                operation.markRejected("reason");
            }
            case FAILED -> operation.markFailed("reason");
            case UNCERTAIN -> operation.markUncertain("reason");
            default -> { /* REQUESTED is the initial status */ }
        }
        return operation;
    }

    private static PortabilityOperation newOperation() {
        return PortabilityOperation.request("key-" + UUID.randomUUID(), "fingerprint", "BEN001",
                new DestinationAccount("001", "1234", "12345-6"),
                List.of(new OperationInstallment("P001", "CONV01", new BigDecimal("150.00"),
                        LocalDate.of(2026, 1, 10))));
    }

    private static PortabilityStatusResult result(Outcome outcome, String reason) {
        return new PortabilityStatusResult(outcome, reason);
    }
}
