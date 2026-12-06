package com.payroll.portability.authorization;

import com.payroll.portability.central.CentralClient;
import com.payroll.portability.common.BeneficiaryIds;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class AuthorizationService {

    private final BeneficiaryAuthorizationRepository repository;
    private final CentralClient centralClient;

    public AuthorizationService(BeneficiaryAuthorizationRepository repository, CentralClient centralClient) {
        this.repository = repository;
        this.centralClient = centralClient;
    }

    /**
     * Registers the beneficiary opt-in. A beneficiary has a single authorization: if one already
     * exists it is returned as is, without calling the Central again.
     */
    public AuthorizationResult authorize(String rawBeneficiaryId) {
        String beneficiaryId = BeneficiaryIds.normalize(rawBeneficiaryId);

        var existing = repository.findByBeneficiaryId(beneficiaryId);
        if (existing.isPresent()) {
            return new AuthorizationResult(existing.get(), false);
        }

        String centralAuthorizationId = centralClient.createAuthorization(beneficiaryId);
        try {
            BeneficiaryAuthorization saved = repository.saveAndFlush(
                    BeneficiaryAuthorization.create(beneficiaryId, centralAuthorizationId));
            return new AuthorizationResult(saved, true);
        } catch (DataIntegrityViolationException ex) {
            // A concurrent request registered the same beneficiary first: keep the stored authorization.
            return repository.findByBeneficiaryId(beneficiaryId)
                    .map(authorization -> new AuthorizationResult(authorization, false))
                    .orElseThrow(() -> ex);
        }
    }

    /**
     * Read-only: returns the stored authorization. Never calls the Central and never creates anything, so it
     * lets a returning beneficiary continue without a new opt-in.
     *
     * @throws BeneficiaryNotAuthorizedException when there is no authorization for the beneficiary
     */
    public BeneficiaryAuthorization getAuthorization(String rawBeneficiaryId) {
        return requireAuthorization(BeneficiaryIds.normalize(rawBeneficiaryId));
    }

    /**
     * Guards features that require the beneficiary opt-in.
     *
     * @throws BeneficiaryNotAuthorizedException when there is no authorization for the beneficiary
     */
    public BeneficiaryAuthorization requireAuthorization(String beneficiaryId) {
        return repository.findByBeneficiaryId(beneficiaryId)
                .orElseThrow(() -> new BeneficiaryNotAuthorizedException(beneficiaryId));
    }

    /**
     * Same as {@link #requireAuthorization(String)}, but locks the authorization row until the current
     * transaction ends. Used to serialize concurrent portability requests of the same beneficiary.
     */
    public BeneficiaryAuthorization lockAuthorization(String beneficiaryId) {
        return repository.findByBeneficiaryIdForUpdate(beneficiaryId)
                .orElseThrow(() -> new BeneficiaryNotAuthorizedException(beneficiaryId));
    }

    public record AuthorizationResult(BeneficiaryAuthorization authorization, boolean created) {
    }
}
