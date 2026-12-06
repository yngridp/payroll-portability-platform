package com.payroll.portability.operation;

import com.payroll.portability.common.BeneficiaryIds;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/**
 * A portability request in canonical form: same intent, same values, regardless of how the client
 * formatted it (case of the beneficiary id, order or duplicates of installment ids, spaces).
 */
public record PortabilityRequest(String beneficiaryId, List<String> installmentIds,
                                 DestinationAccount destinationAccount) {

    private static final String SEPARATOR = "\u001F"; // unit separator: never part of the values

    public static PortabilityRequest of(String beneficiaryId, List<String> installmentIds,
                                        DestinationAccount account) {
        return new PortabilityRequest(
                BeneficiaryIds.normalize(beneficiaryId),
                installmentIds.stream().map(String::trim).distinct().sorted().toList(),
                new DestinationAccount(account.bankCode().trim(), account.branch().trim(),
                        account.accountNumber().trim()));
    }

    /**
     * SHA-256 of the canonical request. Stored with the idempotency key to detect a key reused for
     * a different request.
     */
    public String fingerprint() {
        String canonical = String.join(SEPARATOR,
                beneficiaryId,
                String.join(",", installmentIds),
                destinationAccount.bankCode(),
                destinationAccount.branch(),
                destinationAccount.accountNumber());
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is always available in the JDK", ex);
        }
    }
}
