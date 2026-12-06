package com.payroll.portability.operation;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PortabilityOperationRepository extends JpaRepository<PortabilityOperation, UUID> {

    Optional<PortabilityOperation> findByIdempotencyKey(String idempotencyKey);

    /** The most recent operations of a beneficiary, newest first (bounded to keep the response small). */
    List<PortabilityOperation> findTop20ByBeneficiaryIdOrderByCreatedAtDesc(String beneficiaryId);

    /**
     * Installment ids of the beneficiary that belong to operations in the given statuses.
     */
    @Query("""
            select i.installmentId
            from PortabilityOperation o join o.installments i
            where o.beneficiaryId = :beneficiaryId and o.status in :statuses
            """)
    List<String> findInstallmentIds(@Param("beneficiaryId") String beneficiaryId,
                                    @Param("statuses") Collection<OperationStatus> statuses);
}
