package com.payroll.portability.authorization;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BeneficiaryAuthorizationRepository extends JpaRepository<BeneficiaryAuthorization, UUID> {

    Optional<BeneficiaryAuthorization> findByBeneficiaryId(String beneficiaryId);
}
