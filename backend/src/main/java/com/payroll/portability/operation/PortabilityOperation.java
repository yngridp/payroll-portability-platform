package com.payroll.portability.operation;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A request to port installments of a beneficiary to a new creditor, and its lifecycle at the Central.
 */
@Entity
@Table(name = "portability_operation")
public class PortabilityOperation {

    @Id
    private UUID id;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 100)
    private String idempotencyKey;

    @Column(name = "request_fingerprint", nullable = false, length = 64)
    private String requestFingerprint;

    @Column(name = "beneficiary_id", nullable = false, length = 50)
    private String beneficiaryId;

    @Embedded
    private DestinationAccount destinationAccount;

    // Few rows per operation and always needed in the response, so they are loaded eagerly.
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "portability_operation_installment", joinColumns = @JoinColumn(name = "operation_id"))
    private List<OperationInstallment> installments = new ArrayList<>();

    @Column(name = "protocol", length = 100)
    private String protocol;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private OperationStatus status;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PortabilityOperation() {
        // required by JPA
    }

    public static PortabilityOperation request(String idempotencyKey, String requestFingerprint, String beneficiaryId,
                                               DestinationAccount destinationAccount,
                                               List<OperationInstallment> installments) {
        PortabilityOperation operation = new PortabilityOperation();
        operation.id = UUID.randomUUID();
        operation.idempotencyKey = idempotencyKey;
        operation.requestFingerprint = requestFingerprint;
        operation.beneficiaryId = beneficiaryId;
        operation.destinationAccount = destinationAccount;
        operation.installments = new ArrayList<>(installments);
        operation.status = OperationStatus.REQUESTED;
        operation.createdAt = Instant.now();
        operation.updatedAt = operation.createdAt;
        return operation;
    }

    /** The Central accepted the request and returned the protocol used to follow it. */
    public void markPending(String protocol) {
        this.protocol = protocol;
        changeStatus(OperationStatus.PENDING);
    }

    /** The Central confirmed the portability. */
    public void markConfirmed() {
        changeStatus(OperationStatus.CONFIRMED);
    }

    /** The Central rejected the portability; its reason is kept so the user can see it. */
    public void markRejected(String reason) {
        this.failureReason = reason;
        changeStatus(OperationStatus.REJECTED);
    }

    /** The Central definitely did not register the request. */
    public void markFailed(String reason) {
        this.failureReason = reason;
        changeStatus(OperationStatus.FAILED);
    }

    /** The Central may have registered the request, but we could not learn the outcome. */
    public void markUncertain(String reason) {
        this.failureReason = reason;
        changeStatus(OperationStatus.UNCERTAIN);
    }

    private void changeStatus(OperationStatus newStatus) {
        this.status = newStatus;
        this.updatedAt = Instant.now();
    }

    public boolean matchesFingerprint(String fingerprint) {
        return requestFingerprint.equals(fingerprint);
    }

    public BigDecimal getTotalAmount() {
        return installments.stream().map(OperationInstallment::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public UUID getId() {
        return id;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getBeneficiaryId() {
        return beneficiaryId;
    }

    public DestinationAccount getDestinationAccount() {
        return destinationAccount;
    }

    public List<OperationInstallment> getInstallments() {
        return List.copyOf(installments);
    }

    public String getProtocol() {
        return protocol;
    }

    public OperationStatus getStatus() {
        return status;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
