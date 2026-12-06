package com.payroll.portability.authorization;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * Opt-in given by a beneficiary, allowing the platform to query their discount schedule
 * and request portability on their behalf.
 */
@Entity
@Table(name = "beneficiary_authorization")
public class BeneficiaryAuthorization {

    @Id
    private UUID id;

    @Column(name = "beneficiary_id", nullable = false, unique = true, length = 50)
    private String beneficiaryId;

    @Column(name = "central_authorization_id", nullable = false, length = 100)
    private String centralAuthorizationId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected BeneficiaryAuthorization() {
        // required by JPA
    }

    private BeneficiaryAuthorization(String beneficiaryId, String centralAuthorizationId, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.beneficiaryId = beneficiaryId;
        this.centralAuthorizationId = centralAuthorizationId;
        this.createdAt = createdAt;
    }

    public static BeneficiaryAuthorization create(String beneficiaryId, String centralAuthorizationId) {
        return new BeneficiaryAuthorization(beneficiaryId, centralAuthorizationId, Instant.now());
    }

    public UUID getId() {
        return id;
    }

    public String getBeneficiaryId() {
        return beneficiaryId;
    }

    public String getCentralAuthorizationId() {
        return centralAuthorizationId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
