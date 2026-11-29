package com.ulo.approvals;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ApprovalRequestRefRepository extends JpaRepository<ApprovalRequestRef, Long> {
    boolean existsByEmployeeId(Long employeeId);
}
