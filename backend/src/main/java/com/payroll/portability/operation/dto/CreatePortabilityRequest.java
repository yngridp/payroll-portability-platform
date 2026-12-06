package com.payroll.portability.operation.dto;

import com.payroll.portability.operation.DestinationAccount;
import com.payroll.portability.operation.PortabilityRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CreatePortabilityRequest(
        @NotBlank(message = "beneficiaryId is required")
        @Pattern(regexp = "^\\s*[A-Za-z0-9_-]{1,50}\\s*$",
                message = "beneficiaryId must have up to 50 letters, digits, '_' or '-'")
        String beneficiaryId,

        @NotEmpty(message = "select at least one installment")
        @Size(max = 50, message = "at most 50 installments per request")
        List<@NotBlank(message = "installment ids cannot be blank")
             @Size(max = 50, message = "installment ids have at most 50 characters") String> installmentIds,

        @NotNull(message = "destinationAccount is required")
        @Valid
        DestinationAccountRequest destinationAccount) {

    public PortabilityRequest toDomain() {
        return PortabilityRequest.of(beneficiaryId, installmentIds, new DestinationAccount(
                destinationAccount.bankCode(), destinationAccount.branch(), destinationAccount.accountNumber()));
    }

    public record DestinationAccountRequest(
            @NotBlank(message = "bankCode is required")
            @Pattern(regexp = "^\\s*\\d{3}\\s*$", message = "bankCode must have 3 digits")
            String bankCode,

            @NotBlank(message = "branch is required")
            @Pattern(regexp = "^\\s*\\d{4}\\s*$", message = "branch must have 4 digits")
            String branch,

            @NotBlank(message = "accountNumber is required")
            @Pattern(regexp = "^\\s*\\d{1,12}(-[0-9Xx])?\\s*$",
                    message = "accountNumber must have up to 12 digits and an optional check digit (e.g. 12345-6)")
            String accountNumber) {
    }
}
