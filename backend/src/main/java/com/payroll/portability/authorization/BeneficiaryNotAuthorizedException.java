package com.payroll.portability.authorization;

/**
 * The beneficiary has not given the opt-in required to query the schedule or request portability.
 */
public class BeneficiaryNotAuthorizedException extends RuntimeException {

    public BeneficiaryNotAuthorizedException(String beneficiaryId) {
        super("Beneficiary " + beneficiaryId + " has not authorized the platform yet");
    }
}
