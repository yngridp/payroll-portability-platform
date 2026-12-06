package com.payroll.portability.operation.dto;

import com.payroll.portability.operation.DestinationAccount;
import com.payroll.portability.operation.OperationInstallment;
import com.payroll.portability.operation.OperationStatus;
import com.payroll.portability.operation.PortabilityOperation;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OperationResponse(
        UUID id,
        String beneficiaryId,
        OperationStatus status,
        String protocol,
        String failureReason,
        DestinationAccount destinationAccount,
        List<OperationInstallment> installments,
        BigDecimal totalAmount,
        Instant createdAt,
        Instant updatedAt) {

    public static OperationResponse from(PortabilityOperation operation) {
        return new OperationResponse(
                operation.getId(),
                operation.getBeneficiaryId(),
                operation.getStatus(),
                operation.getProtocol(),
                operation.getFailureReason(),
                operation.getDestinationAccount(),
                operation.getInstallments(),
                operation.getTotalAmount(),
                operation.getCreatedAt(),
                operation.getUpdatedAt());
    }
}
