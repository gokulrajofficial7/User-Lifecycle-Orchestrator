package com.ulo.grants;

import com.ulo.policies.PolicyApp;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AccessGrantRepository extends JpaRepository<AccessGrant, Long> {

    List<AccessGrant> findAllByOrderByGrantedAtDesc();

    List<AccessGrant> findAllByEmployeeIdOrderByGrantedAtDesc(Long employeeId);

    List<AccessGrant> findAllByStatusOrderByGrantedAtDesc(AccessGrantStatus status);

    List<AccessGrant> findByEmployeeManagerIdOrderByGrantedAtDesc(Long managerId);

    Optional<AccessGrant> findFirstByEmployeeIdAndTargetSystemAndEntitlementKeyAndStatusIn(
            Long employeeId,
            PolicyApp targetSystem,
            String entitlementKey,
            List<AccessGrantStatus> statuses
    );

    List<AccessGrant> findAllByEmployeeIdAndTargetSystemAndStatusIn(
            Long employeeId,
            PolicyApp targetSystem,
            List<AccessGrantStatus> statuses
    );
}
