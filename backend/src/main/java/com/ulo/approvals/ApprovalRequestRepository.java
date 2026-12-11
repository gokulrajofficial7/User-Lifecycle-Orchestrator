package com.ulo.approvals;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ApprovalRequestRepository extends JpaRepository<ApprovalRequest, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM ApprovalRequest a WHERE a.id = :id")
    Optional<ApprovalRequest> findByIdForUpdate(@Param("id") Long id);

    List<ApprovalRequest> findAllByOrderByCreatedAtDesc();

    List<ApprovalRequest> findAllByStatusOrderByCreatedAtDesc(ApprovalStatus status);

    List<ApprovalRequest> findAllByStatusAndExpiresAtBefore(ApprovalStatus status, Instant cutoff);

    List<ApprovalRequest> findByEmployeeManagerIdOrderByCreatedAtDesc(Long managerId);

    List<ApprovalRequest> findByEmployeeManagerIdAndStatusOrderByCreatedAtDesc(Long managerId, ApprovalStatus status);

    List<ApprovalRequest> findAllByEmployeeIdAndStatus(Long employeeId, ApprovalStatus status);

    List<ApprovalRequest> findAllByEmployeeIdOrderByCreatedAtDesc(Long employeeId);

    boolean existsByTokenHash(String tokenHash);
}
