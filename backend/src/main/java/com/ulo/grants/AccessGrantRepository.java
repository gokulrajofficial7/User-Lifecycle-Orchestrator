package com.ulo.grants;

import com.ulo.policies.PolicyApp;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AccessGrantRepository extends JpaRepository<AccessGrant, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT g FROM AccessGrant g WHERE g.id = :id")
    Optional<AccessGrant> findByIdForUpdate(@Param("id") Long id);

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

    Optional<AccessGrant> findFirstByRevocationTaskId(Long revocationTaskId);
}
