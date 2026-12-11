package com.ulo.employees;

import com.ulo.approvals.ApprovalRequestRepository;
import com.ulo.approvals.ApprovalStatus;
import com.ulo.audit.AuditService;
import com.ulo.grants.AccessGrantRepository;
import com.ulo.grants.AccessGrantStatus;
import com.ulo.policies.PolicyActionType;
import com.ulo.provisioning.ProvisioningTask;
import com.ulo.provisioning.ProvisioningTaskRepository;
import com.ulo.provisioning.ProvisioningTaskStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * Single authoritative owner of {@link Employee#setStatus(EmployeeStatus)} transitions.
 * Derives lifecycle status from current provisioning tasks, approvals, and verified grants.
 */
@Service
public class EmployeeStatusService {

    private final EmployeeRepository employeeRepository;
    private final ProvisioningTaskRepository taskRepository;
    private final ApprovalRequestRepository approvalRepository;
    private final AccessGrantRepository grantRepository;
    private final AuditService auditService;

    public EmployeeStatusService(EmployeeRepository employeeRepository,
                                 ProvisioningTaskRepository taskRepository,
                                 ApprovalRequestRepository approvalRepository,
                                 AccessGrantRepository grantRepository,
                                 AuditService auditService) {
        this.employeeRepository = employeeRepository;
        this.taskRepository = taskRepository;
        this.approvalRepository = approvalRepository;
        this.grantRepository = grantRepository;
        this.auditService = auditService;
    }

    @Transactional
    public Employee transitionStatus(Employee employee, EmployeeStatus targetStatus, String actor, String reason) {
        EmployeeStatus previous = employee.getStatus();
        if (targetStatus == EmployeeStatus.REVOKED && employee.getRevocationCompletedAt() == null) {
            employee.setRevocationCompletedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        }
        if (previous == targetStatus) {
            return employeeRepository.save(employee);
        }
        employee.setStatus(targetStatus);
        Employee saved = employeeRepository.save(employee);
        auditService.record(
                actor,
                "EMPLOYEE_STATUS_CHANGED",
                "EMPLOYEE",
                String.valueOf(saved.getId()),
                Map.of(
                        "previousStatus", previous != null ? previous.name() : "NONE",
                        "newStatus", targetStatus.name(),
                        "reason", reason != null ? reason : "lifecycle_transition"
                )
        );
        return saved;
    }

    @Transactional
    public Employee recomputeStatus(Employee employee, String actor) {
        List<ProvisioningTask> planTasks = taskRepository.findAllByEmployeeIdAndPlanVersion(
                employee.getId(),
                employee.getPlanVersion()
        );

        boolean hasDead = planTasks.stream().anyMatch(t -> t.getStatus() == ProvisioningTaskStatus.DEAD);
        if (hasDead) {
            return transitionStatus(employee, EmployeeStatus.PARTIAL_FAILURE, actor, "dead_provisioning_task");
        }

        boolean hasActiveTask = planTasks.stream().anyMatch(t ->
                t.getStatus() == ProvisioningTaskStatus.PENDING
                        || t.getStatus() == ProvisioningTaskStatus.RUNNING
                        || t.getStatus() == ProvisioningTaskStatus.FAILED_RETRYING
        );

        boolean hasPendingApproval = !approvalRepository.findAllByEmployeeIdAndStatus(
                employee.getId(), ApprovalStatus.PENDING
        ).isEmpty();

        boolean allRevocationOps = !planTasks.isEmpty() && planTasks.stream().allMatch(t ->
                t.getOperation() == PolicyActionType.REMOVE_FROM_TEAM
                        || t.getOperation() == PolicyActionType.REMOVE_ROLE
                        || t.getOperation() == PolicyActionType.KICK
        );

        if (hasActiveTask) {
            EmployeeStatus inProgressStatus = (allRevocationOps || employee.getStatus() == EmployeeStatus.AUTO_REVOKING)
                    ? EmployeeStatus.AUTO_REVOKING
                    : EmployeeStatus.PROVISIONING;
            return transitionStatus(employee, inProgressStatus, actor, "tasks_in_progress");
        }

        if (hasPendingApproval) {
            return transitionStatus(employee, EmployeeStatus.PENDING_APPROVAL, actor, "approval_pending");
        }

        if (planTasks.isEmpty()) {
            if (employee.getStatus() == EmployeeStatus.AUTO_REVOKING || employee.getStatus() == EmployeeStatus.SCHEDULED_REVOCATION) {
                boolean hasRemainingAccess = grantRepository.findAllByEmployeeIdOrderByGrantedAtDesc(employee.getId())
                        .stream()
                        .anyMatch(g -> g.getStatus() == AccessGrantStatus.ACTIVE || g.getStatus() == AccessGrantStatus.PENDING_USER);
                if (!hasRemainingAccess) {
                    return transitionStatus(employee, EmployeeStatus.REVOKED, actor, "no_remaining_grants");
                }
            }
            return employee;
        }

        boolean allDoneOrCancelled = planTasks.stream().allMatch(t ->
                t.getStatus() == ProvisioningTaskStatus.DONE || t.getStatus() == ProvisioningTaskStatus.CANCELLED
        );
        if (!allDoneOrCancelled) {
            return employee;
        }

        boolean anyDone = planTasks.stream().anyMatch(t -> t.getStatus() == ProvisioningTaskStatus.DONE);
        if (!anyDone && employee.getStatus() == EmployeeStatus.CHANGE_REQUIRES_REVIEW) {
            return employee;
        }

        if (allRevocationOps || employee.getStatus() == EmployeeStatus.AUTO_REVOKING) {
            boolean hasActiveGrant = grantRepository.findAllByEmployeeIdOrderByGrantedAtDesc(employee.getId())
                    .stream()
                    .anyMatch(g -> g.getStatus() == AccessGrantStatus.ACTIVE || g.getStatus() == AccessGrantStatus.PENDING_USER);
            if (!hasActiveGrant) {
                return transitionStatus(employee, EmployeeStatus.REVOKED, actor, "all_revocations_verified");
            }
            return transitionStatus(employee, EmployeeStatus.PARTIAL_FAILURE, actor, "active_grants_remain_after_leaver");
        }

        if (employee.getStatus() == EmployeeStatus.CHANGE_REQUIRES_REVIEW) {
            return employee;
        }

        return transitionStatus(employee, EmployeeStatus.PROVISIONED, actor, "all_tasks_completed");
    }
}
