package com.payroll.portability.authorization.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record CreateAuthorizationRequest(
        @NotBlank(message = "beneficiaryId is required")
        @Pattern(regexp = "^\\s*[A-Za-z0-9_-]{1,50}\\s*$",
                message = "beneficiaryId must have up to 50 letters, digits, '_' or '-'")
        String beneficiaryId) {
}
