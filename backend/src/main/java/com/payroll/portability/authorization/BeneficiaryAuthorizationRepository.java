package com.payroll.portability.authorization;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BeneficiaryAuthorizationRepository extends JpaRepository<BeneficiaryAuthorization, UUID> {

    Optional<BeneficiaryAuthorization> findByBeneficiaryId(String beneficiaryId);

    /**
     * Loads the authorization with a row lock (SELECT ... FOR UPDATE). Must run inside a transaction.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from BeneficiaryAuthorization a where a.beneficiaryId = :beneficiaryId")
    Optional<BeneficiaryAuthorization> findByBeneficiaryIdForUpdate(@Param("beneficiaryId") String beneficiaryId);
}
