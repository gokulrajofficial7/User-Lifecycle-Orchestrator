package com.ulo.residue;

import com.ulo.policies.PolicyApp;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ResidueFindingRepository extends JpaRepository<ResidueFinding, Long> {

    List<ResidueFinding> findAllByOrderByDetectedAtDesc();

    List<ResidueFinding> findByEmployeeManagerIdOrderByDetectedAtDesc(Long managerId);

    boolean existsByEmployeeIdAndTargetSystemAndEntitlementKeyAndStatus(
            Long employeeId,
            PolicyApp targetSystem,
            String entitlementKey,
            String status
    );

    long countByStatus(String status);
}
