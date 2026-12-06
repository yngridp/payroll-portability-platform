package com.payroll.portability.common;

import java.util.Locale;

public final class BeneficiaryIds {

    private BeneficiaryIds() {
    }

    /**
     * Beneficiary ids are case-insensitive for the user (e.g. " ben001 "), but the Central uses upper case.
     */
    public static String normalize(String beneficiaryId) {
        return beneficiaryId.trim().toUpperCase(Locale.ROOT);
    }
}
