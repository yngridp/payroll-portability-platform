package com.payroll.portability.authorization.dto;

import com.payroll.portability.authorization.BeneficiaryAuthorization;
import java.time.Instant;
import java.util.UUID;

public record AuthorizationResponse(
        UUID id,
        String beneficiaryId,
        String centralAuthorizationId,
        Instant createdAt) {

    public static AuthorizationResponse from(BeneficiaryAuthorization authorization) {
        return new AuthorizationResponse(
                authorization.getId(),
                authorization.getBeneficiaryId(),
                authorization.getCentralAuthorizationId(),
                authorization.getCreatedAt());
    }
}
