package com.payroll.portability.operation;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * Account of the new creditor that will receive the ported installments.
 */
@Embeddable
public record DestinationAccount(
        @Column(name = "destination_bank_code", nullable = false, length = 3) String bankCode,
        @Column(name = "destination_branch", nullable = false, length = 5) String branch,
        @Column(name = "destination_account_number", nullable = false, length = 20) String accountNumber) {
}
