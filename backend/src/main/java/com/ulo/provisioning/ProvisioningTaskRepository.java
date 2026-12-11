package com.ulo.provisioning;

import com.ulo.policies.PolicyApp;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface ProvisioningTaskRepository extends JpaRepository<ProvisioningTask, Long> {

    boolean existsByIdempotencyKey(String idempotencyKey);

    List<ProvisioningTask> findAllByOrderByCreatedAtDesc();

    List<ProvisioningTask> findAllByEmployeeIdOrderByCreatedAtDesc(Long employeeId);

    List<ProvisioningTask> findAllByStatusOrderByCreatedAtDesc(ProvisioningTaskStatus status);

    List<ProvisioningTask> findByEmployeeManagerIdOrderByCreatedAtDesc(Long managerId);

    List<ProvisioningTask> findAllByEmployeeIdAndPlanVersion(Long employeeId, Long planVersion);

    List<ProvisioningTask> findAllByEmployeeIdAndStatusIn(Long employeeId, List<ProvisioningTaskStatus> statuses);

    List<ProvisioningTask> findAllByEmployeeIdAndTargetSystemAndStatus(Long employeeId, PolicyApp targetSystem, ProvisioningTaskStatus status);

    List<ProvisioningTask> findAllByApprovalRequestId(Long approvalRequestId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM ProvisioningTask t WHERE t.approvalRequest.id = :approvalRequestId")
    List<ProvisioningTask> findAllByApprovalRequestIdForUpdate(@Param("approvalRequestId") Long approvalRequestId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT t FROM ProvisioningTask t
            WHERE t.status IN (com.ulo.provisioning.ProvisioningTaskStatus.PENDING, com.ulo.provisioning.ProvisioningTaskStatus.FAILED_RETRYING)
              AND (t.nextRetryAt IS NULL OR t.nextRetryAt <= :now)
              AND (t.lockedUntil IS NULL OR t.lockedUntil < :now)
            ORDER BY t.createdAt ASC
            """)
    List<ProvisioningTask> findDueTasksForUpdate(@Param("now") Instant now, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT t FROM ProvisioningTask t
            WHERE t.status = com.ulo.provisioning.ProvisioningTaskStatus.RUNNING
              AND t.lockedUntil IS NOT NULL
              AND t.lockedUntil < :now
            ORDER BY t.lockedUntil ASC
            """)
    List<ProvisioningTask> findExpiredRunningTasksForUpdate(@Param("now") Instant now, Pageable pageable);
}
